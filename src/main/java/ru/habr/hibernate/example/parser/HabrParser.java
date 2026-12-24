package ru.habr.hibernate.example.parser;

import ru.habr.hibernate.example.dto.ParsedPublicationDto;

import java.util.List;

/** Контракт парсера: возвращает статьи, найденные на сайте. */
public interface HabrParser {
    List<ParsedPublicationDto> parseArticles();
}