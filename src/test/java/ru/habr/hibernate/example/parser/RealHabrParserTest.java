package ru.habr.hibernate.example.parser;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RealHabrParserTest {

    private static final String BASE = "https://habr.com";

    private static final String ARTICLE_HTML = """
            <html><body>
            <article class="tm-articles-list__item">
              <a class="tm-user-info__username" href="/ru/users/denis-19/"> denis-19 </a>
              <time datetime="2026-12-14T12:37:00.000Z">5 минут назад</time>
              <a class="tm-title__link" href="/ru/articles/1119984/"><span>Вышел WinRAR 7.30</span></a>
              <span class="tm-article-reading-time__label">8 мин</span>
              <span class="tm-icon-counter__value">1.7K</span>
              <img class="lead-image" src="https://habrastorage.org/cover.jpg">
              <div class="article-formatted-body">Состоялся релиз архиватора.</div>
              <a class="tm-publication-hub__link" href="/ru/hubs/sys_admin/"><span>Системное администрирование *</span></a>
              <a class="tm-publication-hub__link" href="/ru/companies/bothub/articles/"><span>Блог компании BotHub</span></a>
            </article>
            </body></html>
            """;

    private final RealHabrParser parser = new RealHabrParser();

    private static Document html(String text) {
        return Jsoup.parse(text, BASE);
    }

    private Document savedPage(String name) throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/habr/" + name)) {
            assertNotNull(in, "Нет файла /habr/" + name + " в src/test/resources");
            return Jsoup.parse(in, "UTF-8", BASE + "/ru/articles/");
        }
    }

    // разбор статьи

    @Test
    void parsePage_readsAllFieldsOfArticle() {
        List<ParsedPublicationDto> list = parser.parsePage(html(ARTICLE_HTML));

        assertEquals(1, list.size());
        ParsedPublicationDto dto = list.get(0);

        assertEquals("Вышел WinRAR 7.30", dto.title());
        assertEquals("https://habr.com/ru/articles/1119984/", dto.fullTextUrl());
        assertEquals("denis-19", dto.author().nickname());
        assertEquals("denis-19", dto.author().name());
        assertEquals(Integer.valueOf(8), dto.readingTime());
        assertEquals(Integer.valueOf(1700), dto.viewsCount());
        assertEquals("https://habrastorage.org/cover.jpg", dto.imageUrl());
        assertEquals("Состоялся релиз архиватора.", dto.previewText());
        assertEquals(LocalDateTime.ofInstant(Instant.parse("2026-12-14T12:37:00.000Z"), ZoneId.systemDefault()),
                dto.publishedAt());

        // рубрики: звёздочка у хаба убрана, у блога компании slug с префиксом
        assertEquals(2, dto.categories().size());
        assertEquals("sys_admin", dto.categories().get(0).slug());
        assertEquals("Системное администрирование", dto.categories().get(0).title());
        assertEquals("company-bothub", dto.categories().get(1).slug());
        assertEquals("Блог компании BotHub", dto.categories().get(1).title());
    }

    @Test
    void parsePage_skipsArticleWithoutTitle() {
        String noTitle = "<article class=\"tm-articles-list__item\"><span>пусто</span></article>";

        assertTrue(parser.parsePage(html(noTitle)).isEmpty());
    }

    @Test
    void parsePage_missingOptionalFieldsDoNotBreakParsing() {
        String minimal = """
                <article class="tm-articles-list__item">
                  <a class="tm-title__link" href="/ru/articles/1/">Заголовок</a>
                </article>
                """;

        List<ParsedPublicationDto> list = parser.parsePage(html(minimal));

        assertEquals(1, list.size());
        ParsedPublicationDto dto = list.get(0);
        assertEquals("unknown", dto.author().nickname());      // автора на странице нет
        assertNull(dto.publishedAt());
        assertNull(dto.viewsCount());
        assertNull(dto.readingTime());
        assertNull(dto.imageUrl());
        assertTrue(dto.categories().isEmpty());
    }

    // разбор чисел

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {"123;123", "1.7K;1700", "1,5K;1500", "12K;12000", "2.5M;2500000", "1.1K;1100"})
    void parseViews_understandsSuffixes(String text, int expected) {
        assertEquals(Integer.valueOf(expected), parser.parseViews(text));
    }

    @Test
    void parseViews_garbageGivesNull() {
        assertNull(parser.parseViews("abc"));
        assertNull(parser.parseViews(""));
        assertNull(parser.parseViews("K"));
    }

    @Test
    void parseReadingTime_takesMinutes() {
        assertEquals(Integer.valueOf(8), parser.parseReadingTime("8 мин"));
        assertEquals(Integer.valueOf(13), parser.parseReadingTime("13 мин"));
        assertNull(parser.parseReadingTime("мин"));
        assertNull(parser.parseReadingTime(""));
    }

    @Test
    void parseNumber_handlesSeparatorsAndSuffixes() {
        assertEquals(0, new BigDecimal("171").compareTo(parser.parseNumber("171")));
        assertEquals(0, new BigDecimal("1234").compareTo(parser.parseNumber("1 234")));
        assertEquals(0, new BigDecimal("1234").compareTo(parser.parseNumber("1\u00A0234")));   // неразрывный пробел
        assertEquals(0, new BigDecimal("12.5").compareTo(parser.parseNumber("12,5")));
        assertEquals(0, new BigDecimal("1200").compareTo(parser.parseNumber("1.2K")));
        assertEquals(0, new BigDecimal("-5").compareTo(parser.parseNumber("\u22125")));        // типографский минус
        assertNull(parser.parseNumber("abc"));
        assertNull(parser.parseNumber(""));
    }

    @Test
    void toSlug_buildsSlugForHubsAndCompanyBlogs() {
        assertEquals("java", parser.toSlug("/ru/hubs/java/", "Java"));
        assertEquals("company-bothub", parser.toSlug("/ru/companies/bothub/articles/", "Блог компании BotHub"));
        assertEquals("неизвестная", parser.toSlug("/ru/other/", "Неизвестная"));
    }

    // профиль автора

    @Test
    void parseProfile_readsNameRatingAndFollowers() {
        String profile = """
                <html><body>
                <span class="name">Ксения Мосеенкова</span>
                <div class="stat"><div class="counter">171</div><div class="label">Рейтинг</div></div>
                <div class="stat"><div class="counter">228</div><div class="label">Подписчики</div></div>
                </body></html>
                """;

        RealHabrParser.AuthorProfile result = parser.parseProfile(html(profile));

        assertEquals("Ксения Мосеенкова", result.name());
        assertEquals(0, new BigDecimal("171").compareTo(result.rating()));
        assertEquals(Integer.valueOf(228), result.followers());
    }

    @Test
    void parseProfile_pageWithoutStatsGivesNulls() {
        RealHabrParser.AuthorProfile result = parser.parseProfile(html("<html><body>пусто</body></html>"));

        assertNull(result.rating());
        assertNull(result.followers());
    }

    // сохранённые настоящие страницы

    @Test
    void savedFeedPage_isParsedIntoArticles() throws IOException {
        List<ParsedPublicationDto> list = parser.parsePage(savedPage("articles_page1.html"));

        assertTrue(list.size() >= 10, "Ожидалось не меньше 10 статей, найдено " + list.size());
        for (ParsedPublicationDto dto : list) {
            assertFalse(dto.title().isBlank());
            assertTrue(dto.fullTextUrl().startsWith("https://habr.com/"), dto.fullTextUrl());
            assertFalse(dto.author().nickname().isBlank());
        }
        // хотя бы у части статей разобраны остальные поля
        assertTrue(list.stream().anyMatch(d -> d.viewsCount() != null));
        assertTrue(list.stream().anyMatch(d -> d.readingTime() != null));
        assertTrue(list.stream().anyMatch(d -> d.publishedAt() != null));
        assertTrue(list.stream().anyMatch(d -> !d.categories().isEmpty()));
    }

    @Test
    void savedProfilePage_containsRatingAndFollowers() throws IOException {
        RealHabrParser.AuthorProfile result = parser.parseProfile(savedPage("profile.html"));

        assertNotNull(result.rating(), "Рейтинг не найден на сохранённой странице профиля");
        assertNotNull(result.followers(), "Подписчики не найдены на сохранённой странице профиля");
    }
}