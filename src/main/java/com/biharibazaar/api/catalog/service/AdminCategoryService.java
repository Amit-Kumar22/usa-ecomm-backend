package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.dto.AdminCategoryResponse;
import com.biharibazaar.api.catalog.dto.CategoryRequest;

import java.util.List;

public interface AdminCategoryService {

    /**
     * All non-deleted categories (active and inactive), ordered by sort order then name.
     */
    List<AdminCategoryResponse> list();

    AdminCategoryResponse get(String publicId);

    AdminCategoryResponse create(CategoryRequest request);

    AdminCategoryResponse update(String publicId, CategoryRequest request);

    /**
     * Soft delete; refused while the category still has sub-categories or products.
     */
    void delete(String publicId);
}
