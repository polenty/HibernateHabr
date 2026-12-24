package ru.habr.hibernate.example.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.entity.Publication;
import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.repository.PublicationRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PublicationServiceTest {

    private static final String URL = "https://habr.com/ru/articles/1/";

    @Mock private PublicationRepository publicationRepository;
    @Mock private PublicationMapper publicationMapper;

    private PublicationService service;
    private ParsedPublicationDto dto;
    private final Author author = new Author();
    private final Set<Category> categories = Set.of();

    @BeforeEach
    void setUp() {
        service = new PublicationService(publicationRepository, publicationMapper);
        dto = new ParsedPublicationDto(
                "Заголовок", LocalDateTime.of(2026, 12, 1, 10, 0), 5, 100, "превью",
                "https://habr.com/img/1.png", URL,
                new ParsedAuthorDto("ivanov", "Иван", new BigDecimal("4.50"), 10),
                List.of());
    }
    //новая статья создаётся через маппер и сохраняется, а не обновляется
    @Test
    void newArticleIsCreatedAndSaved() {
        Publication created = new Publication();
        when(publicationRepository.findByFullTextUrl(URL)).thenReturn(Optional.empty());
        when(publicationMapper.toPublicationEntity(dto, author, categories)).thenReturn(created);

        service.saveOrUpdate(dto, author, categories);

        verify(publicationRepository).save(created);
        verify(publicationMapper, never()).updatePublicationEntity(any(), any(), any(), any());
    }
    //существующая статья обновляется, повторное сохранение не вызывается (нет дубликатов)
    @Test
    void existingArticleIsUpdatedWithoutSavingDuplicate() {
        Publication existing = new Publication();
        when(publicationRepository.findByFullTextUrl(URL)).thenReturn(Optional.of(existing));

        service.saveOrUpdate(dto, author, categories);

        verify(publicationMapper).updatePublicationEntity(existing, dto, author, categories);
        verify(publicationMapper, never()).toPublicationEntity(any(), any(), any());
        verify(publicationRepository, never()).save(any());
    }
}