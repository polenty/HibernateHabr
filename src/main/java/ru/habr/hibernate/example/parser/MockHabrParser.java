package ru.habr.hibernate.example.parser;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Заглушка парсера: возвращает заранее подготовленные данные. */
public class MockHabrParser implements HabrParser {

    private static final Logger LOG = LogManager.getLogger(MockHabrParser.class);

    private int call = 0;

    @Override
    public List<ParsedPublicationDto> parseArticles() {
        call++;
        LOG.info("Используется MockHabrParser (вызов №{})", call);

        ParsedAuthorDto ivanov = new ParsedAuthorDto("ivanov", "Иван Иванов", new BigDecimal("4.50"), 100 + call);
        ParsedAuthorDto petrova = new ParsedAuthorDto("petrova", "Мария Петрова", new BigDecimal("3.80"), 50 + call);

        ParsedCategoryDto java = new ParsedCategoryDto("java", "Java");
        ParsedCategoryDto sql = new ParsedCategoryDto("sql", "SQL");
        ParsedCategoryDto patterns = new ParsedCategoryDto("patterns", "Паттерны проектирования");

        List<ParsedPublicationDto> list = new ArrayList<>();

        // с третьего вызова у первой статьи добавляется рубрика (проверка обновления связей)
        List<ParsedCategoryDto> firstCategories = call >= 3 ? List.of(java, sql, patterns) : List.of(java, sql);
        list.add(article("Введение в Hibernate", 1, 1000 + call * 10, ivanov, firstCategories));

        list.add(article("Паттерн Repository", 2, 500 + call * 5, petrova, List.of(java, patterns)));

        // третья статья появляется только со второго вызова (проверка добавления новых)
        if (call >= 2) {
            list.add(article("H2 в тестах", 3, 300 + call * 3, ivanov, List.of(sql)));
        }
        return list;
    }

    private ParsedPublicationDto article(String title, int number, int views,
                                         ParsedAuthorDto author, List<ParsedCategoryDto> categories) {
        return new ParsedPublicationDto(
                title,
                LocalDateTime.of(2026, 12, number, 10, 0),
                5 + number,
                views,
                "Краткое описание статьи «" + title + "»",
                "https://habr.com/img/" + number + ".png",
                "https://habr.com/ru/articles/" + number + "/",
                author,
                categories);
    }
}