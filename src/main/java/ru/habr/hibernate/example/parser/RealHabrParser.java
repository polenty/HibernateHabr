package ru.habr.hibernate.example.parser;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Настоящий парсер Habr: статьи из ленты и рейтинг/подписчики авторов со страниц профилей. */
public class RealHabrParser implements HabrParser {

    private static final Logger LOG = LogManager.getLogger(RealHabrParser.class);

    private static final String BASE_URL = "https://habr.com";
    private static final int START_PAGE = 1;
    private static final int END_PAGE = 3;

    /** Как долго считать данные профиля автора свежими (чтобы не открывать профили каждый цикл). */
    private static final Duration PROFILE_TTL = Duration.ofHours(1);
    private static final AuthorProfile EMPTY_PROFILE = new AuthorProfile(null, null, null, Instant.EPOCH);

    private final Map<String, AuthorProfile> profileCache = new HashMap<>();

    /** Данные со страницы профиля автора. */
    record AuthorProfile(String name, BigDecimal rating, Integer followers, Instant fetchedAt) {}

    //загрузка страниц (сеть)

    @Override
    public List<ParsedPublicationDto> parseArticles() {
        List<ParsedPublicationDto> articles = new ArrayList<>();

        for (int page = START_PAGE; page <= END_PAGE; page++) {
            String url = page == 1
                    ? BASE_URL + "/ru/articles/"
                    : BASE_URL + "/ru/articles/page" + page + "/";

            try {
                LOG.info("Загружается страница Habr: {}", url);

                Document document = Jsoup.connect(url)
                        .userAgent("Mozilla/5.0")
                        .timeout(15000)
                        .get();

                articles.addAll(parsePage(document));

            } catch (IOException e) {
                LOG.error("Не удалось загрузить страницу: {}", url, e);
            }
            pause();
        }

        LOG.info("Всего найдено статей: {}", articles.size());
        return withAuthorProfiles(articles);
    }

    // разбор страницы ленты

    /** Разбирает уже загруженную страницу ленты. */
    List<ParsedPublicationDto> parsePage(Document document) {
        List<ParsedPublicationDto> result = new ArrayList<>();

        for (Element article : document.select("article.tm-articles-list__item")) {
            try {
                ParsedPublicationDto dto = parseArticle(article);
                if (dto != null) {
                    result.add(dto);
                }
            } catch (Exception e) {
                LOG.error("Ошибка разбора отдельной статьи", e);
            }
        }
        return result;
    }

    private ParsedPublicationDto parseArticle(Element article) {
        Element link = article.selectFirst("a.tm-title__link");

        if (link == null) {
            LOG.warn("Статья без заголовка пропущена");
            return null;
        }

        String title = link.text();
        String fullTextUrl = link.absUrl("href");

        //автор
        Element authorElement = article.selectFirst("a.tm-user-info__username");

        String nickname = "unknown";
        String authorName = "unknown";

        if (authorElement != null) {
            authorName = authorElement.text().trim();

            String authorHref = authorElement.attr("href");
            if (!authorHref.isBlank()) {
                String[] parts = authorHref.split("/");
                nickname = parts[parts.length - 1];

                if (nickname.isBlank()) {
                    nickname = authorName;
                }
            } else {
                nickname = authorName;
            }
        }

        //дата публикации
        LocalDateTime publishedAt = null;
        Element time = article.selectFirst("time");

        if (time != null && !time.attr("datetime").isBlank()) {
            publishedAt = LocalDateTime.ofInstant(
                    Instant.parse(time.attr("datetime")),
                    ZoneId.systemDefault()
            );
        }

        //время чтения и просмотры
        Element readingTimeElement = article.selectFirst(".tm-article-reading-time__label");
        Integer readingTime = readingTimeElement == null ? null : parseReadingTime(readingTimeElement.text());

        Element viewsElement = article.selectFirst(".tm-icon-counter__value");
        Integer viewsCount = viewsElement == null ? null : parseViews(viewsElement.text());

        //картинка и превью
        Element cover = article.selectFirst("img.lead-image");
        String imageUrl = null;

        if (cover != null) {
            imageUrl = cover.hasAttr("data-src")
                    ? cover.absUrl("data-src")
                    : cover.absUrl("src");
        }

        Element previewElement = article.selectFirst(".article-formatted-body");
        String previewText = previewElement == null ? null : previewElement.text();

        //рубрики
        List<ParsedCategoryDto> categories = new ArrayList<>();

        for (Element hub : article.select("a.tm-publication-hub__link")) {
            String categoryTitle = hub.text().replaceAll("\\s*\\*\\s*$", "").trim();

            if (!categoryTitle.isBlank()) {
                categories.add(new ParsedCategoryDto(toSlug(hub.attr("href"), categoryTitle), categoryTitle));
            }
        }

        //рейтинг и подписчики автора доб из его профиля
        ParsedAuthorDto author = new ParsedAuthorDto(nickname, authorName, null, null);

        return new ParsedPublicationDto(
                title,
                publishedAt,
                readingTime,
                viewsCount,
                previewText,
                imageUrl,
                fullTextUrl,
                author,
                categories
        );
    }

    /** /ru/hubs/java/ даёт «java», /ru/companies/bothub/articles/ даёт «company-bothub». */
    String toSlug(String href, String title) {
        String slug = null;

        if (href.contains("/hubs/")) {
            slug = href.substring(href.indexOf("/hubs/") + 6).replace("/", "");
        } else if (href.contains("/companies/")) {
            String rest = href.substring(href.indexOf("/companies/") + 11);
            slug = "company-" + rest.split("/")[0];
        }

        if (slug == null || slug.isBlank()) {
            slug = title.toLowerCase();
        }
        return slug;
    }

    //профили авторов

    /** Подставляет в статьи рейтинг и подписчиков авторов (профиль автора открывается не чаще раза за цикл). */
    private List<ParsedPublicationDto> withAuthorProfiles(List<ParsedPublicationDto> articles) {
        Map<String, AuthorProfile> thisCycle = new HashMap<>();
        List<ParsedPublicationDto> result = new ArrayList<>();

        for (ParsedPublicationDto a : articles) {
            AuthorProfile profile = getProfile(a.author().nickname(), thisCycle);

            ParsedAuthorDto author = new ParsedAuthorDto(
                    a.author().nickname(),
                    profile.name() != null ? profile.name() : a.author().name(),
                    profile.rating(),
                    profile.followers());

            result.add(new ParsedPublicationDto(
                    a.title(), a.publishedAt(), a.readingTime(), a.viewsCount(),
                    a.previewText(), a.imageUrl(), a.fullTextUrl(), author, a.categories()));
        }
        return result;
    }

    /** Профиль из кэша (если он свежий) или со страницы автора. */
    private AuthorProfile getProfile(String nickname, Map<String, AuthorProfile> thisCycle) {
        if (nickname == null || nickname.equals("unknown")) {
            return EMPTY_PROFILE;
        }
        if (thisCycle.containsKey(nickname)) {
            return thisCycle.get(nickname);
        }

        AuthorProfile cached = profileCache.get(nickname);
        AuthorProfile profile;

        if (cached != null && Duration.between(cached.fetchedAt(), Instant.now()).compareTo(PROFILE_TTL) < 0) {
            profile = cached;
        } else {
            pause();
            AuthorProfile fresh = fetchProfile(nickname);
            if (fresh != null) {
                profileCache.put(nickname, fresh);
                profile = fresh;
            } else {
                // сбой: берём старое значение, если оно есть
                profile = cached != null ? cached : EMPTY_PROFILE;
            }
        }

        thisCycle.put(nickname, profile);
        return profile;
    }

    /** Открывает https://habr.com/ru/users/<ник>/ и разбирает страницу профиля. */
    private AuthorProfile fetchProfile(String nickname) {
        String url = BASE_URL + "/ru/users/" + nickname + "/";

        try {
            Document doc = Jsoup.connect(url).userAgent("Mozilla/5.0").timeout(15000).get();
            AuthorProfile profile = parseProfile(doc);

            if (profile.rating() == null && profile.followers() == null) {
                LOG.warn("На странице профиля {} не найдены рейтинг и подписчики (возможно, изменилась вёрстка)", url);
            } else {
                LOG.info("Профиль автора {}: рейтинг {}, подписчиков {}", nickname, profile.rating(), profile.followers());
            }
            return profile;

        } catch (IOException e) {
            LOG.warn("Не удалось загрузить профиль автора {}: {}", nickname, e.getMessage());
            return null;
        }
    }

    /** Разбирает уже загруженную страницу профиля (без сети): имя, рейтинг и число подписчиков. */
    AuthorProfile parseProfile(Document doc) {
        BigDecimal rating = null;
        Integer followers = null;

        // блоки вида <div class="stat"><div class="counter">171</div><div class="label">Рейтинг</div></div>
        for (Element stat : doc.select("div.stat")) {
            Element counter = stat.selectFirst(".counter");
            Element label = stat.selectFirst(".label");
            if (counter == null || label == null) {
                continue;
            }

            String labelText = label.text().toLowerCase();
            if (labelText.contains("рейтинг")) {
                rating = parseNumber(counter.text());
            } else if (labelText.contains("подписчик")) {
                BigDecimal value = parseNumber(counter.text());
                followers = value == null ? null : value.intValue();
            }
        }

        Element nameElement = doc.selectFirst("span.name");
        String name = nameElement == null ? null : nameElement.text().trim();

        return new AuthorProfile(name, rating, followers, Instant.now());
    }

    //разбор чисел

    Integer parseReadingTime(String value) {
        try {
            String digits = value.replaceAll("[^0-9]", "");
            return digits.isBlank() ? null : Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    Integer parseViews(String value) {
        try {
            String normalized = value.trim()
                    .toUpperCase()
                    .replace(",", ".");

            if (normalized.endsWith("K")) {
                double number = Double.parseDouble(normalized.substring(0, normalized.length() - 1));
                return (int) Math.round(number * 1000);
            }

            if (normalized.endsWith("M")) {
                double number = Double.parseDouble(normalized.substring(0, normalized.length() - 1));
                return (int) Math.round(number * 1_000_000);
            }

            String digits = normalized.replaceAll("[^0-9]", "");
            return digits.isBlank() ? null : Integer.parseInt(digits);

        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** «171», «1 234», «12,5», «1.2K», «2M», «−5» превращаются в число. */
    BigDecimal parseNumber(String text) {
        try {
            String s = text.trim().toUpperCase()
                    .replace("\u00A0", "").replace(" ", "")
                    .replace(',', '.').replace('\u2212', '-');

            BigDecimal multiplier = BigDecimal.ONE;
            if (s.endsWith("K")) {
                multiplier = BigDecimal.valueOf(1000);
                s = s.substring(0, s.length() - 1);
            } else if (s.endsWith("M")) {
                multiplier = BigDecimal.valueOf(1_000_000);
                s = s.substring(0, s.length() - 1);
            }
            return new BigDecimal(s).multiply(multiplier);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Небольшая пауза между запросами, чтобы не нагружать сайт. */
    private void pause() {
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}