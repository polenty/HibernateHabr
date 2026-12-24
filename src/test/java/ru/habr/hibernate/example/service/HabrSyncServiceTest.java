package ru.habr.hibernate.example.service;

import org.hibernate.Session;
import static org.mockito.ArgumentMatchers.eq;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Category;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HabrSyncServiceTest {

    @Mock private SessionFactory sessionFactory;
    @Mock private Session session;
    @Mock private Transaction transaction;
    @Mock private AuthorService authorService;
    @Mock private CategoryService categoryService;
    @Mock private PublicationService publicationService;

    private HabrSyncService syncService;

    @BeforeEach
    void setUp() {
        // цепочка получения сессии и транзакции Hibernate
        when(sessionFactory.getCurrentSession()).thenReturn(session);
        when(session.beginTransaction()).thenReturn(transaction);

        syncService = new HabrSyncService(sessionFactory, authorService, categoryService, publicationService);
    }

    private ParsedPublicationDto dto(String url, String nickname) {
        return new ParsedPublicationDto(
                "Заголовок", LocalDateTime.of(2026, 12, 1, 10, 0), 5, 100, "превью",
                "https://habr.com/img/1.png", url,
                new ParsedAuthorDto(nickname, "Имя", new BigDecimal("4.50"), 10),
                List.of(new ParsedCategoryDto("java", "Java")));
    }
    //автор, рубрики, публикация сохраняются по порядку, затем commit, rollback не вызывается
    @Test
    void savesAllPartsInOrderAndCommits() {
        ParsedPublicationDto dto = dto("https://habr.com/ru/articles/1/", "ivanov");
        Author author = new Author();
        Set<Category> categories = Set.of(new Category());
        when(authorService.saveOrUpdate(dto.author())).thenReturn(author);
        when(categoryService.saveOrUpdateAll(dto.categories())).thenReturn(categories);

        syncService.saveOrUpdateArticles(List.of(dto));

        InOrder order = inOrder(authorService, categoryService, publicationService, transaction);
        order.verify(authorService).saveOrUpdate(dto.author());
        order.verify(categoryService).saveOrUpdateAll(dto.categories());
        order.verify(publicationService).saveOrUpdate(dto, author, categories);
        order.verify(transaction).commit();
        verify(transaction, never()).rollback();
    }
    //на каждую статью своя транзакция и свой commit
    @Test
    void everyArticleGetsItsOwnTransaction() {
        ParsedPublicationDto dto = dto("https://habr.com/ru/articles/1/", "ivanov");

        // повторная синхронизация той же статьи: на каждую своя транзакция и свой commit
        syncService.saveOrUpdateArticles(List.of(dto));
        syncService.saveOrUpdateArticles(List.of(dto));

        verify(sessionFactory, times(2)).getCurrentSession();
        verify(session, times(2)).beginTransaction();
        verify(transaction, times(2)).commit();
        verify(publicationService, times(2)).saveOrUpdate(any(), any(), any());
    }
    //при сбое БД транзакция откатывается, commit не вызывается, исключение не вылетает наружу
    @Test
    void rollsBackTransactionWhenSavingFails() {
        ParsedPublicationDto dto = dto("https://habr.com/ru/articles/1/", "ivanov");
        when(authorService.saveOrUpdate(dto.author())).thenThrow(new RuntimeException("Сбой БД"));
        when(transaction.isActive()).thenReturn(true);

        // ошибка не должна «вылетать» из синхронизации: сервис её логирует
        assertDoesNotThrow(() -> syncService.saveOrUpdateArticles(List.of(dto)));

        verify(transaction).rollback();
        verify(transaction, never()).commit();
        verifyNoInteractions(categoryService, publicationService);
    }
    //сбой одной статьи откатывает только её, следующая сохраняется
    @Test
    void failureOfOneArticleDoesNotStopOthers() {
        ParsedPublicationDto broken = dto("https://habr.com/ru/articles/1/", "broken");
        ParsedPublicationDto good = dto("https://habr.com/ru/articles/2/", "good");
        when(authorService.saveOrUpdate(broken.author())).thenThrow(new RuntimeException("Сбой БД"));
        when(transaction.isActive()).thenReturn(true);

        syncService.saveOrUpdateArticles(List.of(broken, good));

        verify(transaction, times(1)).rollback();   // откатилась только первая
        verify(transaction, times(1)).commit();     // вторая сохранилась
        verify(publicationService).saveOrUpdate(eq(good), any(), any());
    }
}