package ru.habr.hibernate.example.mapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.entity.Info;
import ru.habr.hibernate.example.entity.Publication;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PublicationMapperTest {

    private static final String URL = "https://habr.com/ru/articles/1/";

    private final ParsedCategoryDto javaDto = new ParsedCategoryDto("java", "Java");
    private final ParsedCategoryDto sqlDto = new ParsedCategoryDto("sql", "SQL");

    private PublicationMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new PublicationMapper();
    }

    private ParsedPublicationDto dto(String title, int views, List<ParsedCategoryDto> categories) {
        return new ParsedPublicationDto(
                title,
                LocalDateTime.of(2026, 12, 1, 10, 0),
                7,
                views,
                "превью",
                "https://habr.com/img/1.png",
                URL,
                new ParsedAuthorDto("ivanov", "Иван Иванов", new BigDecimal("4.50"), 100),
                categories);
    }
    //Проверка корректности создания сущности Publication, должны
    //корректно устанавливаться двусторонние связи.
    @Test
    void toPublicationEntity_createsEntityWithBothSidesOfRelations() {
        ParsedPublicationDto dto = dto("Статья", 1000, List.of(javaDto, sqlDto));
        Author author = mapper.toAuthorEntity(dto.author());
        Category java = mapper.toCategoryEntity(javaDto);
        Category sql = mapper.toCategoryEntity(sqlDto);
        Set<Category> categories = new HashSet<>(List.of(java, sql));

        Publication publication = mapper.toPublicationEntity(dto, author, categories);

        // простые поля
        assertEquals("Статья", publication.getTitle());
        assertEquals(Integer.valueOf(1000), publication.getViewsCount());
        assertEquals(Integer.valueOf(7), publication.getReadingTime());

        // автор: связь установлена с обеих сторон
        assertSame(author, publication.getAuthor());
        assertTrue(author.getPublications().contains(publication));

        // info: связь один к одному с обеих сторон
        Info info = publication.getInfo();
        assertNotNull(info);
        assertSame(publication, info.getPublication());
        assertEquals(URL, info.getFullTextUrl());
        assertEquals("https://habr.com/img/1.png", info.getImageUrl());

        // категории: многие ко многим с обеих сторон
        assertEquals(2, publication.getCategories().size());
        assertTrue(publication.getCategories().contains(java));
        assertTrue(publication.getCategories().contains(sql));
        assertTrue(java.getPublications().contains(publication));
        assertTrue(sql.getPublications().contains(publication));
    }
    //Обновление полей существующей статьи должно выполняться без
    //потери первичного ключа.
    @Test
    void updatePublicationEntity_updatesFieldsAndKeepsPrimaryKey() {
        Author author = mapper.toAuthorEntity(dto("x", 0, List.of()).author());
        Category java = mapper.toCategoryEntity(javaDto);
        Category sql = mapper.toCategoryEntity(sqlDto);
        Publication publication = mapper.toPublicationEntity(
                dto("Старый заголовок", 100, List.of(javaDto, sqlDto)),
                author, new HashSet<>(List.of(java, sql)));
        publication.setId(42L);                    // имитируем статью, уже сохранённую в БД
        Info infoBefore = publication.getInfo();

        ParsedPublicationDto fresh = dto("Новый заголовок", 999, List.of(javaDto));
        mapper.updatePublicationEntity(publication, fresh, author,
                new HashSet<>(List.of(mapper.toCategoryEntity(javaDto))));

        // первичный ключ и сам объект Info сохранились
        assertEquals(Long.valueOf(42L), publication.getId());
        assertSame(infoBefore, publication.getInfo());

        // поля обновились
        assertEquals("Новый заголовок", publication.getTitle());
        assertEquals(Integer.valueOf(999), publication.getViewsCount());

        // рубрика SQL убрана с обеих сторон, Java осталась
        assertEquals(1, publication.getCategories().size());
        assertTrue(publication.getCategories().stream().anyMatch(c -> "java".equals(c.getSlug())));
        assertFalse(sql.getPublications().contains(publication));
    }
}