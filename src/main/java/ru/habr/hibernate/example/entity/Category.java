package ru.habr.hibernate.example.entity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import jakarta.persistence.Entity;

@Entity
@Table(name = "categories")
@Getter
@Setter
@NoArgsConstructor
public class Category {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "slug", length = 128, nullable = false)
    private String slug; // часть URL на список статей
    @Column(name = "title", length = 128, nullable = false)
    private String title;

    @ManyToMany(mappedBy = "categories")
    private Set<Publication> publications = new HashSet<>();

    //2
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Category other)) return false;
        return slug != null && slug.equals(other.getSlug());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(slug);
    }
}

