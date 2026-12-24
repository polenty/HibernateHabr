package ru.habr.hibernate.example.repository;

import org.hibernate.Session;
import org.hibernate.SessionFactory;

import java.util.List;
import java.util.Optional;

public abstract class BaseRepository<T, ID> {

    protected final SessionFactory sessionFactory;
    private final Class<T> entityClass;

    protected BaseRepository(SessionFactory sessionFactory, Class<T> entityClass) {
        this.sessionFactory = sessionFactory;
        this.entityClass = entityClass;
    }
    protected Session getSession() {
        return sessionFactory.getCurrentSession();
    }
    public T save(T entity) {
        getSession().persist(entity);
        return entity;
    }
    public T update(T entity) {
        return getSession().merge(entity);
    }
    public Optional<T> findById(ID id) {
        return Optional.ofNullable(getSession().find(entityClass, id)); //в ентит таблице ищем айди и возв либо найд сущность либо пустой опшионал
    }
    public List<T> findAll() {
        return getSession().createQuery("FROM " + entityClass.getSimpleName(), entityClass)
                .getResultList();
    }
    public void delete(T entity) {
        Session session = getSession();
        session.remove(session.contains(entity) ? entity : session.merge(entity));
    }
}
