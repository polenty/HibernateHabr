# Модульные тесты сервисов (Mockito)

Сессия, транзакция и зависимости подменены моками, база не запускается.
Отличия от методички: в проекте логика разделена на сервисы, поэтому мокаются
`AuthorService`, `CategoryService`, `PublicationService` (а не репозитории), а сессия
берётся через `getCurrentSession()` (а не `openSession()`).

## HabrSyncServiceTest

| Тест | Что проверяет |
|---|---|
| `savesAllPartsInOrderAndCommits` | автор, рубрики, публикация сохраняются по порядку, затем commit, rollback не вызывается |
| `everyArticleGetsItsOwnTransaction` | на каждую статью своя транзакция и свой commit |
| `rollsBackTransactionWhenSavingFails` | при сбое БД транзакция откатывается, commit не вызывается, исключение не вылетает наружу |
| `failureOfOneArticleDoesNotStopOthers` | сбой одной статьи откатывает только её, следующая сохраняется |

## PublicationServiceTest

| Тест | Что проверяет |
|---|---|
| `newArticleIsCreatedAndSaved` | новая статья создаётся через маппер и сохраняется |
| `existingArticleIsUpdatedWithoutSavingDuplicate` | существующая статья обновляется, повторное сохранение не вызывается (нет дубликатов) |

Ход проведения: 6 тестов, все пройдены. Сообщения `ERROR ... Сбой БД` в логе вызваны самими
тестами отката (сбой имитируется намеренно).