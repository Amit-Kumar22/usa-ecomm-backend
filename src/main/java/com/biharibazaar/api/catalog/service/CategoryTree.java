package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.dto.CategoryNodeResponse;
import com.biharibazaar.api.catalog.dto.CategoryRef;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable snapshot of the storefront category tree: active, non-deleted categories whose
 * ancestors are all active. Built by {@link CategoryTreeService} and cached.
 */
public final class CategoryTree {

    private final List<CategoryNodeResponse> roots;
    private final Map<String, Set<Long>> subtreeIdsBySlug;
    private final Map<Long, List<CategoryRef>> breadcrumbsById;

    CategoryTree(List<CategoryNodeResponse> roots, Map<String, Set<Long>> subtreeIdsBySlug,
                 Map<Long, List<CategoryRef>> breadcrumbsById) {
        this.roots = List.copyOf(roots);
        this.subtreeIdsBySlug = Map.copyOf(subtreeIdsBySlug);
        this.breadcrumbsById = Map.copyOf(breadcrumbsById);
    }

    public List<CategoryNodeResponse> roots() {
        return roots;
    }

    /**
     * Ids of the category and all its visible descendants, or empty when the slug is not visible.
     */
    public Optional<Set<Long>> subtreeIds(String slug) {
        return Optional.ofNullable(subtreeIdsBySlug.get(slug));
    }

    public boolean isVisible(Long categoryId) {
        return breadcrumbsById.containsKey(categoryId);
    }

    /**
     * Root-to-category path, or empty when the category is not visible.
     */
    public List<CategoryRef> breadcrumbs(Long categoryId) {
        return breadcrumbsById.getOrDefault(categoryId, List.of());
    }

    static List<CategoryRef> append(List<CategoryRef> path, CategoryRef ref) {
        List<CategoryRef> copy = new ArrayList<>(path);
        copy.add(ref);
        return Collections.unmodifiableList(copy);
    }
}
