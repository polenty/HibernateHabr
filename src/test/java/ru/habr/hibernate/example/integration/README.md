# Интеграционные тесты

Проверяют связку маппер + сервисы + репозитории + Hibernate на реальной in-memory H2.
Конфигурация: `src/test/resources/hibernate.cfg.xml` (режим `create-drop`, чистая база на каждый тест).

## HabrSyncIntegrationTest

| Тест | Сценарий |
|---|---|
| `firstSync_savesArticlesWithoutDuplicatingSharedAuthorAndCategories` | две статьи с общим автором и рубрикой: в БД 2 статьи, 1 автор, 2 рубрики, 3 связи |
| `repeatedSync_updatesViewsAndAuthorRatingWithoutDuplicates` | повторная синхронизация: просмотры, рейтинг и подписчики автора обновлены, дубликатов нет |
| `brokenArticle_isRolledBackAndLeavesNoOrphanRecords` | статья с `title = null` откатывается вместе с её автором и рубрикой, «сирот» в таблицах нет |
| `publicationIsNotLostInHashSetBeforeAndAfterSave` | `Publication` не пропадает из `HashSet` до сохранения (`id == null`) и после присвоения `id` |
| `publicationsAreEqualByIdAndUnsavedOnesAreDifferent` | сравнение публикаций по `id` |
| `authorAndCategoryAreEqualByNaturalKey` | `Author` и `Category` равны по естественному ключу (ник, slug) |

Ход проведения: 6 тестов, все пройдены. Запись `ERROR ... not-null property references a null`
в логе вызвана тестом отката намеренно.