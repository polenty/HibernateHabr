package ru.habr.hibernate.example;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.parser.HabrParser;
import ru.habr.hibernate.example.service.HabrSyncService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

/** Тесты планировщика: HabrApplication запускается без Hibernate и H2, только цикл парсер + сервис. */
@ExtendWith(MockitoExtension.class)
class HabrApplicationSchedulerTest {

    private static final long INTERVAL_MS = 100;
    private static final long WAIT_MS = 3000;     // запас, чтобы тест не «мигал» на медленной машине

    @Mock private HabrParser parser;
    @Mock private HabrSyncService syncService;

    private HabrApplication app;
    private final List<ParsedPublicationDto> articles = List.of(new ParsedPublicationDto(
            "Заголовок", LocalDateTime.of(2026, 12, 1, 10, 0), 5, 100, "превью",
            "https://habr.com/img/1.png", "https://habr.com/ru/articles/1/",
            new ParsedAuthorDto("ivanov", "Иван", new BigDecimal("4.50"), 10),
            List.of()));

    @BeforeEach
    void setUp() {
        app = new HabrApplication();
    }

    @AfterEach
    void tearDown() {
        // не app.stop(): он вызывает LogManager.shutdown() и отключил бы логирование для остальных тестов
        app.stopScheduler();
    }
    //задача запускается повторно через заданный интервал (не менее 3 раз)
    @Test
    void runsTaskRepeatedlyWithGivenInterval() {
        when(parser.parseArticles()).thenReturn(articles);

        app.startScheduler(parser, syncService, INTERVAL_MS, TimeUnit.MILLISECONDS);

        // за несколько интервалов задача должна запуститься минимум трижды
        verify(parser, timeout(WAIT_MS).atLeast(3)).parseArticles();
        verify(syncService, timeout(WAIT_MS).atLeast(3)).saveOrUpdateArticles(articles);
    }
    //после сбоя парсера в первом цикле следующие циклы продолжаются
    @Test
    void keepsRunningAfterParserFailure() {
        // первый цикл: парсер падает, дальше работает
        when(parser.parseArticles())
                .thenThrow(new RuntimeException("Парсер упал"))
                .thenReturn(articles);

        app.startScheduler(parser, syncService, INTERVAL_MS, TimeUnit.MILLISECONDS);

        verify(parser, timeout(WAIT_MS).atLeast(3)).parseArticles();
        verify(syncService, timeout(WAIT_MS).atLeast(2)).saveOrUpdateArticles(articles);
    }
    //после сбоя сохранения в первом цикле следующие циклы продолжаются
    @Test
    void keepsRunningAfterDatabaseFailure() {
        when(parser.parseArticles()).thenReturn(articles);
        // первый цикл: сохранение падает, дальше работает
        doThrow(new RuntimeException("БД недоступна"))
                .doNothing()
                .when(syncService).saveOrUpdateArticles(anyList());

        app.startScheduler(parser, syncService, INTERVAL_MS, TimeUnit.MILLISECONDS);

        verify(syncService, timeout(WAIT_MS).atLeast(3)).saveOrUpdateArticles(articles);
    }
    //после остановки планировщика новые запуски не происходят
    @Test
    void stopPreventsFurtherRuns() throws InterruptedException {
        when(parser.parseArticles()).thenReturn(articles);

        app.startScheduler(parser, syncService, INTERVAL_MS, TimeUnit.MILLISECONDS);
        verify(parser, timeout(WAIT_MS).atLeast(2)).parseArticles();
        app.stopScheduler();

        int callsAtStop = mockingDetails(parser).getInvocations().size();
        Thread.sleep(5 * INTERVAL_MS);

        assertEquals(callsAtStop, mockingDetails(parser).getInvocations().size());
    }
}