package ru.habr.hibernate.example.integration;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.entity.Publication;
import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.repository.AuthorRepository;
import ru.habr.hibernate.example.repository.CategoryRepository;
import ru.habr.hibernate.example.repository.PublicationRepository;
import ru.habr.hibernate.example.service.AuthorService;
import ru.habr.hibernate.example.service.CategoryService;
import ru.habr.hibernate.example.service.HabrSyncService;
import ru.habr.hibernate.example.service.PublicationService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/** Интеграционные тесты: маппер + сервисы + репозитории + Hibernate + реальная in-memory H2. */
class HabrSyncIntegrationTest {

    private static final String URL_1 = "https://habr.com/ru/articles/1/";
    private static final String URL_2 = "https://habr.com/ru/articles/2/";

    private final ParsedCategoryDto java = new ParsedCategoryDto("java", "Java");
    private final ParsedCategoryDto sql = new ParsedCategoryDto("sql", "SQL");

    private SessionFactory sessionFactory;
    private PublicationRepository publicationRepository;
    private HabrSyncService syncService;

    /** Значения, прочитанные из БД внутри транзакции (после её закрытия ленивые связи уже недоступны). */
    private record Snapshot(Integer views, BigDecimal authorRating, Integer authorFollowers) {}

    @BeforeEach
    void setUp() {
        sessionFactory = new Configuration().configure().buildSessionFactory();

        PublicationMapper mapper = new PublicationMapper();
        AuthorRepository authorRepository = new AuthorRepository(sessionFactory);
        CategoryRepository categoryRepository = new CategoryRepository(sessionFactory);
        publicationRepository = new PublicationRepository(sessionFactory);

        syncService = new HabrSyncService(
                sessionFactory,
                new AuthorService(authorRepository, mapper),
                new CategoryService(categoryRepository, mapper),
                new PublicationService(publicationRepository, mapper));
    }

    @AfterEach
    void tearDown() {
        sessionFactory.close();
    }

    private ParsedPublicationDto dto(String title, String url, int views,
                                     String nickname, String rating, int followers,
                                     List<ParsedCategoryDto> categories) {
        return new ParsedPublicationDto(
                title, LocalDateTime.of(2026, 12, 1, 10, 0), 5, views, "превью",
                "https://habr.com/img/x.png", url,
                new ParsedAuthorDto(nickname, "Имя " + nickname, new BigDecimal(rating), followers),
                categories);
    }

    /** Выполняет работу в одной транзакции и возвращает результат. */
    private <T> T inTransaction(Function<Session, T> work) {
        Session session = sessionFactory.getCurrentSession();
        Transaction tx = session.beginTransaction();
        try {
            T result = work.apply(session);
            tx.commit();
            return result;
        } catch (RuntimeException e) {
            if (tx.isActive()) {
                tx.rollback();
            }
            throw e;
        }
    }

    private long count(String entity) {
        return inTransaction(s -> s.createQuery("select count(e) from " + entity + " e", Long.class).getSingleResult());
    }

    private long countLinks() {
        return inTransaction(s -> s.createNativeQuery("select count(*) from publication_categories", Long.class)
                .getSingleResult());
    }

    // 1 Тест первичного сохранения (Insert). Тест должен сохранять статьи
    //без дублирования общих авторов и категорий.

    @Test
    void firstSync_savesArticlesWithoutDuplicatingSharedAuthorAndCategories() {
        List<ParsedPublicationDto> dtos = List.of(
                dto("Статья 1", URL_1, 100, "ivanov", "4.50", 100, List.of(java)),
                dto("Статья 2", URL_2, 200, "ivanov", "4.50", 100, List.of(java, sql)));

        syncService.saveOrUpdateArticles(dtos);

        assertEquals(2, count("Publication"));
        assertEquals(2, count("Info"));
        assertEquals(1, count("Author"));      // общий автор не продублирован
        assertEquals(2, count("Category"));    // «java» общая, «sql» одна
        assertEquals(3, countLinks());         // связи: статья1-java, статья2-java, статья2-sql
    }

    // 2 Тест повторной синхронизации (Update / Idempotency). Тест должен
    //обновлять просмотры и рейтинг при повторной синхронизации

    @Test
    void repeatedSync_updatesViewsAndAuthorRatingWithoutDuplicates() {
        syncService.saveOrUpdateArticles(List.of(
                dto("Статья", URL_1, 100, "ivanov", "4.50", 100, List.of(java))));

        // тот же адрес статьи, но просмотры, рейтинг и подписчики автора изменились
        syncService.saveOrUpdateArticles(List.of(
                dto("Статья", URL_1, 999, "ivanov", "7.25", 250, List.of(java))));

        assertEquals(1, count("Publication"));
        assertEquals(1, count("Info"));
        assertEquals(1, count("Author"));
        assertEquals(1, count("Category"));

        Snapshot snapshot = inTransaction(s -> {
            Publication p = publicationRepository.findByFullTextUrl(URL_1).orElseThrow();
            return new Snapshot(p.getViewsCount(), p.getAuthor().getRating(), p.getAuthor().getFollowersCount());
        });
        assertEquals(999, snapshot.views());
        assertEquals(0, new BigDecimal("7.25").compareTo(snapshot.authorRating()));
        assertEquals(250, snapshot.authorFollowers());
    }

    //3 Тест отката транзакции (Rollback). Тест, который должен откатывать
    //транзакцию при передаче некорректных данных. Нужно убедиться,
    //что ни в какие таблицы не попали «осиротевшие» записи.

    @Test
    void brokenArticle_isRolledBackAndLeavesNoOrphanRecords() {
        ParsedPublicationDto good = dto("Нормальная", URL_1, 100, "good", "4.50", 10, List.of(java));
        // заголовок null нарушает nullable=false, а автор и рубрика этой статьи успевают сохраниться ДО ошибки
        ParsedPublicationDto broken = dto(null, URL_2, 50, "orphan", "1.00", 1,
                List.of(new ParsedCategoryDto("orphan-cat", "Сирота")));

        syncService.saveOrUpdateArticles(List.of(good, broken));

        // сохранилась только корректная статья
        assertEquals(1, count("Publication"));
        assertEquals(1, count("Info"));
        assertEquals(1, count("Author"));      // автор «orphan» откатился вместе со статьёй
        assertEquals(1, count("Category"));    // рубрика «orphan-cat» тоже
        assertEquals(1, countLinks());

        List<String> nicknames = inTransaction(s ->
                s.createQuery("select a.nickname from Author a", String.class).getResultList());
        assertEquals(List.of("good"), nicknames);
    }

    // 4 Тест equals и hashCode сущностей. Проверяет, что сущность
    //Publication не «теряется» в HashSet до сохранения в БД (когда
    //id == null) и после вызова save() (когда id присвоен базой).

    @Test
    void publicationIsNotLostInHashSetBeforeAndAfterSave() {
        Publication publication = new Publication();      // id == null
        publication.setTitle("Статья");
        Set<Publication> set = new HashSet<>();
        set.add(publication);
        assertNull(publication.getId());
        assertTrue(set.contains(publication));            // до сохранения

        inTransaction(s -> {
            Author author = new Author();
            author.setNickname("ivanov");
            author.setName("Иван");
            s.persist(author);
            author.addPublication(publication);
            s.persist(publication);
            return null;
        });

        assertNotNull(publication.getId());               // id присвоен базой
        assertTrue(set.contains(publication));            // хэш не изменился, статья не «потерялась»
    }

    @Test
    void publicationsAreEqualByIdAndUnsavedOnesAreDifferent() {
        Publication a = new Publication();
        Publication b = new Publication();
        assertNotEquals(a, b);                            // оба без id: разные объекты

        a.setId(1L);
        b.setId(1L);
        assertEquals(a, b);                               // одинаковый id: одна и та же статья
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void authorAndCategoryAreEqualByNaturalKey() {
        Author first = new Author();
        first.setNickname("ivanov");
        Author second = new Author();
        second.setNickname("ivanov");
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());

        Category c1 = new Category();
        c1.setSlug("java");
        Category c2 = new Category();
        c2.setSlug("java");
        Set<Category> set = new HashSet<>(List.of(c1));
        assertTrue(set.contains(c2));                     // «Java» из БД и «Java» от парсера считаются одной рубрикой
    }
}