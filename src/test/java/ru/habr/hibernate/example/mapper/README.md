# Тесты маппера

`PublicationMapperTest`: модульные тесты без БД и Hibernate.
(В методичке класс назван `ArticleMapper`; в проекте он называется `PublicationMapper`.)

| Тест | Что проверяет |
|---|---|
| `toPublicationEntity_createsEntityWithBothSidesOfRelations` | поля статьи заполнены, связи с автором, `Info` и рубриками установлены с обеих сторон |
| `updatePublicationEntity_updatesFieldsAndKeepsPrimaryKey` | при обновлении поля меняются, первичный ключ и объект `Info` сохраняются, лишняя рубрика снимается |

Ход проведения: 2 теста, все пройдены.