
package ru.habr.hibernate.example.service;

import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.repository.CategoryRepository;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final PublicationMapper publicationMapper;

    public CategoryService(CategoryRepository categoryRepository, PublicationMapper publicationMapper) {
        this.categoryRepository = categoryRepository;
        this.publicationMapper = publicationMapper;
    }

    public Set<Category> saveOrUpdateAll(List<ParsedCategoryDto> dtos) {
        Set<Category> categories = new HashSet<>();

        for (ParsedCategoryDto dto : dtos) {
            Category category = categoryRepository.findBySlug(dto.slug())
                    .map(existingCategory -> {
                        publicationMapper.updateCategoryEntity(existingCategory, dto);
                        return existingCategory;
                    })
                    .orElseGet(() -> {
                        Category newCategory = publicationMapper.toCategoryEntity(dto);
                        return categoryRepository.save(newCategory);
                    });
            categories.add(category);
        }
        return categories;
    }
}
