# HibernateHabr

Приложение собирает статьи с habr.com и сохраняет их в базу данных через ORM Hibernate.
Лабораторная работа 5 по «Введению в Java-технологии» и лабораторная работа 5 по «Тестированию ПО».

## Что делает приложение

1. Парсер (`RealHabrParser`) загружает ленту статей Habr и профили авторов (рейтинг, подписчики).
2. Данные упаковываются в DTO (`ParsedPublicationDto`).
3. `PublicationMapper` превращает DTO в сущности Hibernate.
4. Сервисы (`AuthorService`, `CategoryService`, `PublicationService`) решают, что создать, а что обновить.
5. `HabrSyncService` выполняет это для каждой статьи в отдельной транзакции (commit или rollback).
6. Данные хранятся в in-memory СУБД H2. Синхронизация повторяется по расписанию.

Есть режим заглушки: `MockHabrParser` отдаёт готовые данные, которые меняются от вызова к вызову.

## Технологии

Java 21, Maven, Hibernate ORM 7.4, H2, jsoup, Lombok, Log4j2.
Тестирование: JUnit 5, Mockito, JaCoCo.

## Структура проекта

    src/main/java/ru/habr/hibernate/example/
        entity/       сущности: Publication, Info, Author, Category
        repository/   репозитории (BaseRepository и наследники)
        dto/          ParsedPublicationDto
        mapper/       PublicationMapper
        service/      HabrSyncService, AuthorService, CategoryService, PublicationService
        parser/       HabrParser, RealHabrParser, MockHabrParser
        HabrApplication.java, Main.java
    src/main/resources/   hibernate.cfg.xml, log4j2.xml
    src/test/java/ru/habr/hibernate/example/
        mapper/       тесты маппера
        service/      модульные тесты сервисов (Mockito)
        integration/  интеграционные тесты на H2
        parser/       тесты парсера на сохранённых страницах
        (корень)      тесты планировщика (HabrApplicationSchedulerTest)
    src/test/resources/   hibernate.cfg.xml для тестов, habr/*.html

## База данных

Таблицы: `authors`, `publications`, `infos`, `categories`, `publication_categories`.
Связи: автор к публикациям (один ко многим), публикация к `infos` (один к одному),
публикации к рубрикам (многие ко многим).

## Запуск

В IntelliJ IDEA запустить `Main`:
- без аргументов: настоящий парсер, обновление раз в 5 минут;
- с аргументом `mock`: заглушка, обновление раз в 10 секунд.

Консоль H2 пока работает приложение: http://localhost:8082,
JDBC URL `jdbc:h2:mem:habrdb`, пользователь `user`, пароль `user`.

Логи пишутся в `logs/info.log` (штатные события) и `logs/error.log` (ошибки).

## Тестирование

Запуск: `mvn clean test` (отчёт о покрытии появится в `target/site/jacoco/index.html`).

Пирамида тестов:

| Уровень | Где | Что проверяет | Тестов |
|---|---|---|---|
| Модульные | `mapper`, `service` | маппер и сервисы без БД, на моках (Mockito) | 8 |
| Интеграционные | `integration` | маппер + сервисы + репозитории + Hibernate на реальной H2 | 6 |
| Парсер | `parser` | разбор сохранённых страниц Habr без сети | 17 |
| Планировщик | корневой пакет | периодичность и «живучесть» при сбоях | 4 |
| **Всего** | | | **35** |

Подробности и сценарии: в `README.md` каждой папки с тестами.

## Покрытие кода (JaCoCo)

| Показатель | Значение |
|---|---|
| Инструкции | 62 % |
| Ветвления | 53 % |
| Строки | 65 % |
| Методы | 72 % |
| Классы | 86 % |

По пакетам (инструкции): `service` 100 %, `dto` 100 %, `mapper` 96 %, `entity` 70 %,
`repository` 58 %, `parser` 53 %, корневой пакет 25 %.

Что не покрыто и почему:
- `Main` и запуск/остановка приложения в `HabrApplication` требуют поднять H2-сервер, Hibernate
  и потоки целиком; проверялись ручным запуском;
- сетевые методы `RealHabrParser` (`parseArticles`, загрузка профиля) ходят на сайт;
  разбор страниц покрыт тестами на сохранённом HTML;
- `MockHabrParser` и часть методов репозиториев используются только при ручной проверке.

![Покрытие кода (JaCoCo)](doc/jacoco.png)