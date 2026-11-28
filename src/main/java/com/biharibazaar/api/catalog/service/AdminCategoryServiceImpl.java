package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.domain.Category;
import com.biharibazaar.api.catalog.dto.AdminCategoryResponse;
import com.biharibazaar.api.catalog.dto.CategoryRequest;
import com.biharibazaar.api.catalog.mapper.CatalogMapper;
import com.biharibazaar.api.catalog.repository.CategoryRepository;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.media.domain.MediaAsset;
import com.biharibazaar.api.media.service.MediaService;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class AdminCategoryServiceImpl implements AdminCategoryService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final MediaService mediaService;
    private final CatalogMapper mapper;
    private final CatalogCacheInvalidator cacheInvalidator;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<AdminCategoryResponse> list() {
        return categoryRepository.findAllLive().stream().map(mapper::adminCategory).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AdminCategoryResponse get(String publicId) {
        return mapper.adminCategory(require(publicId));
    }

    @Override
    @Transactional
    public AdminCategoryResponse create(CategoryRequest request) {
        String slug = CatalogRules.resolveSlug(request.slug(), request.name(), null, categoryRepository::existsBySlug,
                "category");
        Category category = new Category(slug, request.name().strip());
        apply(category, request);
        categoryRepository.save(category);
        cacheInvalidator.invalidateAfterCommit();
        return mapper.adminCategory(category);
    }

    @Override
    @Transactional
    public AdminCategoryResponse update(String publicId, CategoryRequest request) {
        Category category = require(publicId);
        category.changeSlug(CatalogRules.resolveSlug(request.slug(), request.name(), category.getSlug(),
                categoryRepository::existsBySlug, "category"));
        apply(category, request);
        cacheInvalidator.invalidateAfterCommit();
        return mapper.adminCategory(category);
    }

    @Override
    @Transactional
    public void delete(String publicId) {
        Category category = require(publicId);
        if (categoryRepository.existsByParentAndDeletedAtIsNull(category)) {
            throw new ConflictException(ErrorCode.CATEGORY_NOT_EMPTY, "Move or delete the sub-categories first.");
        }
        if (productRepository.existsByCategoryAndDeletedAtIsNull(category)) {
            throw new ConflictException(ErrorCode.CATEGORY_NOT_EMPTY, "Move or delete the products in this category first.");
        }
        category.softDelete(Instant.now(clock));
        cacheInvalidator.invalidateAfterCommit();
    }

    private void apply(Category category, CategoryRequest request) {
        Category parent = null;
        if (request.parentId() != null && !request.parentId().isBlank()) {
            parent = categoryRepository.findByPublicIdAndDeletedAtIsNull(request.parentId())
                    .orElseThrow(() -> ValidationException.ofField("parentId", "Unknown category", "Exists"));
            requireNoCycle(category, parent);
        }
        MediaAsset image = request.imageAssetId() == null || request.imageAssetId().isBlank()
                ? null : mediaService.requireReady(request.imageAssetId());
        category.update(request.name().strip(), CatalogRules.blankToNull(request.description()), parent, image,
                request.sortOrder() == null ? 0 : request.sortOrder(), request.active() == null || request.active());
    }

    private static void requireNoCycle(Category category, Category newParent) {
        Set<String> seen = new HashSet<>();
        for (Category cursor = newParent; cursor != null; cursor = cursor.getParent()) {
            if (cursor.equals(category) || !seen.add(cursor.getPublicId())) {
                throw ValidationException.ofField("parentId", "A category cannot be placed under itself or its descendants",
                        "NoCycle");
            }
        }
    }

    private Category require(String publicId) {
        return categoryRepository.findByPublicIdAndDeletedAtIsNull(publicId)
                .orElseThrow(() -> NotFoundException.of("Category", publicId));
    }
}
