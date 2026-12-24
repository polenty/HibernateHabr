
package ru.habr.hibernate.example.service;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Category;

import java.util.List;
import java.util.Set;

public class HabrSyncService {

    private static final Logger LOG = LogManager.getLogger(HabrSyncService.class);

    private final SessionFactory sessionFactory;
    private final AuthorService authorService;
    private final CategoryService categoryService;
    private final PublicationService publicationService;

    public HabrSyncService(SessionFactory sessionFactory,
                           AuthorService authorService,
                           CategoryService categoryService,
                           PublicationService publicationService) {
        this.sessionFactory = sessionFactory;
        this.authorService = authorService;
        this.categoryService = categoryService;
        this.publicationService = publicationService;
    }

    public void saveOrUpdateArticles(List<ParsedPublicationDto> dtos) {
        for (ParsedPublicationDto dto : dtos) {
            saveOrUpdateSingleArticle(dto);
        }
    }

    private void saveOrUpdateSingleArticle(ParsedPublicationDto dto) {
        Session session = sessionFactory.getCurrentSession();
        Transaction transaction = session.beginTransaction();
        try {
            Author author = authorService.saveOrUpdate(dto.author());
            Set<Category> categories = categoryService.saveOrUpdateAll(dto.categories());
            publicationService.saveOrUpdate(dto, author, categories);

            transaction.commit();

        } catch (Exception e) {
            if (transaction.isActive()) transaction.rollback();
            LOG.error("Ошибка при синхронизации статьи [{}]: {}", dto.fullTextUrl(), e.getMessage(), e);
        }
    }
}
