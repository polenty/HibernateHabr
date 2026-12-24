
package ru.habr.hibernate.example.service;

import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.repository.AuthorRepository;

public class AuthorService {

    private final AuthorRepository authorRepository;
    private final PublicationMapper publicationMapper;

    public AuthorService(AuthorRepository authorRepository, PublicationMapper publicationMapper) {
        this.authorRepository = authorRepository;
        this.publicationMapper = publicationMapper;
    }

    public Author saveOrUpdate(ParsedAuthorDto dto) {
        return authorRepository.findByNickname(dto.nickname())
                .map(existingAuthor -> {
                    publicationMapper.updateAuthorEntity(existingAuthor, dto);
                    return existingAuthor;
                })
                .orElseGet(() -> {
                    Author newAuthor = publicationMapper.toAuthorEntity(dto);
                    return authorRepository.save(newAuthor);
                });
    }
}
