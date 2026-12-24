package ru.habr.hibernate.example.mapper;

import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.entity.Info;
import ru.habr.hibernate.example.entity.Publication;

import java.util.ArrayList;
import java.util.Set;

/** Превращает DTO, полученные от парсера, в сущности Hibernate и обновляет существующие сущности. */
public class PublicationMapper {

    public Author toAuthorEntity(ParsedAuthorDto dto) {
        Author author = new Author();
        author.setNickname(dto.nickname());
        updateAuthorEntity(author, dto);
        return author;
    }

    /** Обновляет изменчивые поля автора (никнейм это ключ, он не меняется). */
    public void updateAuthorEntity(Author author, ParsedAuthorDto dto) {
        author.setName(dto.name());
        if (dto.rating() != null) {
            author.setRating(dto.rating());
        }
        if (dto.followersCount() != null) {
            author.setFollowersCount(dto.followersCount());
        }
    }

    public Category toCategoryEntity(ParsedCategoryDto dto) {
        Category category = new Category();
        category.setSlug(dto.slug());
        updateCategoryEntity(category, dto);
        return category;
    }

    /** Обновляет название рубрики (slug это ключ, он не меняется). */
    public void updateCategoryEntity(Category category, ParsedCategoryDto dto) {
        category.setTitle(dto.title());
    }

    public Publication toPublicationEntity(ParsedPublicationDto dto, Author author, Set<Category> categories) {
        Publication publication = new Publication();
        //4
        fillBasicFields(publication, dto);

        Info info = new Info();
        info.setFullTextUrl(dto.fullTextUrl());
        info.setImageUrl(dto.imageUrl());
        publication.setInfo(info);

        author.addPublication(publication);
        categories.forEach(publication::addCategory);
        return publication;
    }

    /** Обновляет уже сохранённую публикацию данными свежего парсинга. */
    public void updatePublicationEntity(Publication publication, ParsedPublicationDto dto, Author author, Set<Category> categories) {
        fillBasicFields(publication, dto);

        if (publication.getInfo() == null) {
            publication.setInfo(new Info());
        }
        publication.getInfo().setFullTextUrl(dto.fullTextUrl());
        publication.getInfo().setImageUrl(dto.imageUrl());

        publication.setAuthor(author);

        //убир рубрики, котор нет, и доб нов
        for (Category old : new ArrayList<>(publication.getCategories())) {
            if (!categories.contains(old)) {
                publication.removeCategory(old);
            }
        }
        categories.forEach(publication::addCategory);
    }

    /** Простые поля, общие для создания и обновления. */
    private void fillBasicFields(Publication publication, ParsedPublicationDto dto) {
        publication.setTitle(dto.title());
        publication.setPublishedAt(dto.publishedAt());
        publication.setReadingTime(dto.readingTime());
        publication.setViewsCount(dto.viewsCount());
        publication.setPreviewText(dto.previewText());
    }
}