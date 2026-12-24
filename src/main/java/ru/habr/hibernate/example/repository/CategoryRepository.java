package ru.habr.hibernate.example.repository;

import org.hibernate.SessionFactory;
import ru.habr.hibernate.example.entity.Category;

import java.util.Optional;

public class CategoryRepository extends BaseRepository<Category, Long> {

    public CategoryRepository(SessionFactory sessionFactory) {
        super(sessionFactory, Category.class);
    }

    public Optional<Category> findBySlug(String slug) {
        return getSession()
                .createQuery("FROM Category c WHERE c.slug = :slug", Category.class)
                .setParameter("slug", slug)
                .uniqueResultOptional();
    }
}