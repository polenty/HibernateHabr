
package ru.habr.hibernate.example.service;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.entity.Publication;
import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.repository.PublicationRepository;

import java.util.Set;

public class PublicationService {

    private static final Logger LOG = LogManager.getLogger(PublicationService.class);

    private final PublicationRepository publicationRepository;
    private final PublicationMapper publicationMapper;

    public PublicationService(PublicationRepository publicationRepository, PublicationMapper publicationMapper) {
        this.publicationRepository = publicationRepository;
        this.publicationMapper = publicationMapper;
    }

    public void saveOrUpdate(ParsedPublicationDto dto, Author author, Set<Category> categories) {
        publicationRepository.findByFullTextUrl(dto.fullTextUrl())
                .ifPresentOrElse(
                        existingPub -> {
                            publicationMapper.updatePublicationEntity(
                                    existingPub, dto, author, categories
                            );
                            LOG.info("Обновлена статья: {}", dto.fullTextUrl());
                        },
                        () -> {
                            Publication newPub = publicationMapper.toPublicationEntity(
                                    dto, author, categories
                            );
                            publicationRepository.save(newPub);
                            LOG.info("Добавлена статья: {}", dto.fullTextUrl());
                        }
                );
    }
}
