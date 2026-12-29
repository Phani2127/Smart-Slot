package com.smartslot.category.service;

import com.smartslot.category.dto.CategoryRequest;
import com.smartslot.category.dto.CategoryResponse;
import com.smartslot.category.entity.Category;
import com.smartslot.category.repository.CategoryRepository;
import com.smartslot.exception.ConflictException;
import com.smartslot.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listActive() {
        return categoryRepository.findByActiveTrueOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listAll() {
        return categoryRepository.findAllByOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        String name = request.name().trim();
        String slug = toSlug(request.slug() == null || request.slug().isBlank() ? name : request.slug());
        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Category name already exists");
        }
        if (categoryRepository.existsBySlug(slug)) {
            throw new ConflictException("Category slug already exists");
        }
        Category category = new Category(name, slug, trimOrNull(request.description()), trimOrNull(request.iconUrl()));
        if (request.active() != null) {
            category.setActive(request.active());
        }
        return toResponse(categoryRepository.save(category));
    }

    @Transactional
    public CategoryResponse update(UUID id, CategoryRequest request) {
        Category category = findByIdOrThrow(id);
        String name = request.name().trim();
        String slug = toSlug(request.slug() == null || request.slug().isBlank() ? name : request.slug());

        if (!category.getName().equalsIgnoreCase(name) && categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Category name already exists");
        }
        if (!category.getSlug().equals(slug) && categoryRepository.existsBySlug(slug)) {
            throw new ConflictException("Category slug already exists");
        }

        category.setName(name);
        category.setSlug(slug);
        category.setDescription(trimOrNull(request.description()));
        category.setIconUrl(trimOrNull(request.iconUrl()));
        if (request.active() != null) {
            category.setActive(request.active());
        }
        return toResponse(categoryRepository.save(category));
    }

    @Transactional
    public CategoryResponse setActive(UUID id, boolean active) {
        Category category = findByIdOrThrow(id);
        category.setActive(active);
        return toResponse(categoryRepository.save(category));
    }

    @Transactional(readOnly = true)
    public Category findByIdOrThrow(UUID id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
    }

    private CategoryResponse toResponse(Category c) {
        return new CategoryResponse(c.getId(), c.getName(), c.getSlug(), c.getDescription(), c.getIconUrl(), c.isActive());
    }

    private String toSlug(String raw) {
        return raw.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s-]", "")
                .replaceAll("\\s+", "-")
                .replaceAll("-+", "-");
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
