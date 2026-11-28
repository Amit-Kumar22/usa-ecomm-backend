package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.domain.Category;
import com.biharibazaar.api.catalog.dto.CategoryNodeResponse;
import com.biharibazaar.api.catalog.dto.CategoryRef;
import com.biharibazaar.api.catalog.mapper.CatalogMapper;
import com.biharibazaar.api.catalog.repository.CategoryRepository;
import com.biharibazaar.api.config.CacheConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CategoryTreeService {

    private final CategoryRepository categoryRepository;
    private final CatalogMapper mapper;

    @Cacheable(cacheNames = CacheConfig.CATEGORY_TREE, key = "'storefront'")
    @Transactional(readOnly = true)
    public CategoryTree storefrontTree() {
        List<Category> all = categoryRepository.findAllLive();
        Map<Long, List<Category>> childrenByParent = new HashMap<>();
        List<Category> roots = new ArrayList<>();
        for (Category category : all) {
            if (category.getParent() == null) {
                roots.add(category);
            } else {
                childrenByParent.computeIfAbsent(category.getParent().getId(), id -> new ArrayList<>()).add(category);
            }
        }
        Map<String, Set<Long>> subtreeIds = new HashMap<>();
        Map<Long, List<CategoryRef>> breadcrumbs = new HashMap<>();
        List<CategoryNodeResponse> nodes = new ArrayList<>();
        for (Category root : roots) {
            if (root.isActive()) {
                nodes.add(build(root, List.of(), childrenByParent, subtreeIds, breadcrumbs, new HashSet<>()));
            }
        }
        return new CategoryTree(nodes, subtreeIds, breadcrumbs);
    }

    private CategoryNodeResponse build(Category category, List<CategoryRef> path, Map<Long, List<Category>> childrenByParent,
                                       Map<String, Set<Long>> subtreeIds, Map<Long, List<CategoryRef>> breadcrumbs,
                                       Set<Long> visiting) {
        if (!visiting.add(category.getId())) {
            throw new IllegalStateException("Category cycle detected at " + category.getSlug());
        }
        List<CategoryRef> ownPath = CategoryTree.append(path, new CategoryRef(category.getSlug(), category.getName()));
        breadcrumbs.put(category.getId(), ownPath);
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(category.getId());
        List<CategoryNodeResponse> children = new ArrayList<>();
        for (Category child : childrenByParent.getOrDefault(category.getId(), List.of())) {
            if (child.isActive()) {
                children.add(build(child, ownPath, childrenByParent, subtreeIds, breadcrumbs, visiting));
                ids.addAll(subtreeIds.get(child.getSlug()));
            }
        }
        subtreeIds.put(category.getSlug(), Set.copyOf(ids));
        return new CategoryNodeResponse(category.getPublicId(), category.getSlug(), category.getName(),
                category.getDescription(), mapper.imageUrl(category.getImage()), List.copyOf(children));
    }
}
