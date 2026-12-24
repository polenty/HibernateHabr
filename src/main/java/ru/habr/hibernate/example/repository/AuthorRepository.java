package ru.habr.hibernate.example.repository;

import org.hibernate.SessionFactory;
import ru.habr.hibernate.example.entity.Author;

import java.util.Optional;

public class AuthorRepository extends BaseRepository<Author, Long> {

    public AuthorRepository(SessionFactory sessionFactory) {
        super(sessionFactory, Author.class);
    }

    public Optional<Author> findByNickname(String nickname) {
        return getSession()
                .createQuery("FROM Author a WHERE a.nickname = :nickname", Author.class)
                .setParameter("nickname", nickname)
                .uniqueResultOptional();
    }
}