package ru.habr.hibernate.example.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Данные одной статьи, полученные парсером с сайта. */
public record ParsedPublicationDto(
        String title,
        LocalDateTime publishedAt,
        Integer readingTime,
        Integer viewsCount,
        String previewText,
        String imageUrl,
        String fullTextUrl,
        ParsedAuthorDto author,
        List<ParsedCategoryDto> categories
) {
    public record ParsedAuthorDto(
            String nickname,
            String name,
            BigDecimal rating,
            Integer followersCount
    ) {}

    public record ParsedCategoryDto(
            String slug,
            String title
    ) {}
}