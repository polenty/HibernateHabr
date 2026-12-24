
package ru.habr.hibernate.example;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.h2.tools.Server;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;

import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.parser.HabrParser;
import ru.habr.hibernate.example.parser.RealHabrParser;
import ru.habr.hibernate.example.repository.AuthorRepository;
import ru.habr.hibernate.example.repository.CategoryRepository;
import ru.habr.hibernate.example.repository.PublicationRepository;
import ru.habr.hibernate.example.service.AuthorService;
import ru.habr.hibernate.example.service.CategoryService;
import ru.habr.hibernate.example.service.HabrSyncService;
import ru.habr.hibernate.example.service.PublicationService;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class HabrApplication {

    private static final Logger LOG = LogManager.getLogger(HabrApplication.class);

    private SessionFactory sessionFactory; //подключение
    private Server webServer;
    private ScheduledExecutorService scheduler; //планировщик

    public void start() {
        try {
            startH2Console();
            initializeHibernate();
            registerShutdownHook();

            LOG.info("Приложение успешно запущено.");
        } catch (Exception e) {
            LOG.error("Ошибка при запуске приложения", e);
            stop();
            throw new RuntimeException(e);
        }
    }

    //веб-консол H2
    private void startH2Console() throws SQLException {
        webServer = Server.createWebServer("-web", "-webPort", "8082").start();
        LOG.info("H2 консоль доступна по адресу: {}", webServer.getURL());
    }

    //созд Hibernate - связь джавы и sql. созд репозит и сервисов
    private void initializeHibernate() {
        sessionFactory = new Configuration().configure().buildSessionFactory();

        AuthorRepository authorRepository = new AuthorRepository(sessionFactory);
        CategoryRepository categoryRepository = new CategoryRepository(sessionFactory);
        PublicationRepository publicationRepository = new PublicationRepository(sessionFactory);

        PublicationMapper publicationMapper = new PublicationMapper();

        AuthorService authorService = new AuthorService(authorRepository, publicationMapper);
        CategoryService categoryService = new CategoryService(categoryRepository, publicationMapper);
        PublicationService publicationService = new PublicationService(publicationRepository, publicationMapper);

        HabrSyncService syncService = new HabrSyncService(
                sessionFactory,
                authorService,
                categoryService,
                publicationService
        );

        HabrParser habrParser = new RealHabrParser();

        LOG.info("Приложение запущено с парсером: {}",
                habrParser.getClass().getSimpleName());

        startScheduler(habrParser, syncService, 10, TimeUnit.SECONDS);
    }

    //настр периодического запуска парсера
    void startScheduler(HabrParser habrParser, HabrSyncService syncService, long delay, TimeUnit unit) {
        scheduler = Executors.newSingleThreadScheduledExecutor(); //планировщик задач в отдельном потоке

        Runnable syncTask = () -> { //созд задачу
            try {
                List<ParsedPublicationDto> parsedArticles = habrParser.parseArticles();

                if (!parsedArticles.isEmpty()) {
                    syncService.saveOrUpdateArticles(parsedArticles); //маппим и сохр в бд с помощью сервиса
                    LOG.info("Синхронизировано статей: {}", parsedArticles.size());
                } else {
                    LOG.info("Новых данных не получено.");
                }
            } catch (Exception e) {
                LOG.error("Ошибка во время выполнения задачи: {}", e.getMessage(), e);
            }
        };
        scheduler.scheduleWithFixedDelay(syncTask, 0, delay, unit);
    }

    // Остановка планировщика для тестов
    void stopScheduler() {
        if (scheduler != null) {
            scheduler.shutdown();
            try {
                if (!scheduler.awaitTermination(10, TimeUnit.SECONDS)) scheduler.shutdownNow();
            } catch (InterruptedException e) {
                scheduler.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    //регистр перехватчика завершения прогр
    private void registerShutdownHook() {
        Runtime.getRuntime().addShutdownHook(new Thread(this::stop));
    }

    //освобождение ресурсов
    private void stop() {
        LOG.info("Остановка приложения...");

        stopScheduler();
        if (sessionFactory != null && !sessionFactory.isClosed()) sessionFactory.close(); //закр hibernate и соед с бд
        if (webServer != null) webServer.stop();

        LOG.info("Ресурсы успешно освобождены.");
        LogManager.shutdown();
    }
}
