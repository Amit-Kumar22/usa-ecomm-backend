package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.dto.AdminProductFilter;
import com.biharibazaar.api.catalog.dto.AdminProductResponse;
import com.biharibazaar.api.catalog.dto.AdminProductSummaryResponse;
import com.biharibazaar.api.catalog.dto.ProductImageCreateRequest;
import com.biharibazaar.api.catalog.dto.ProductImageUpdateRequest;
import com.biharibazaar.api.catalog.dto.ProductRequest;
import com.biharibazaar.api.catalog.dto.ProductStatusRequest;
import com.biharibazaar.api.catalog.dto.VariantRequest;
import com.biharibazaar.api.common.web.PageResponse;
import org.springframework.data.domain.Pageable;

/**
 * Admin product management. Every write returns the full product so the admin UI can refresh in one call.
 */
public interface AdminProductService {

    PageResponse<AdminProductSummaryResponse> search(AdminProductFilter filter, Pageable pageable);

    AdminProductResponse get(String productId);

    AdminProductResponse create(ProductRequest request);

    AdminProductResponse update(String productId, ProductRequest request);

    AdminProductResponse changeStatus(String productId, ProductStatusRequest request);

    void delete(String productId);

    AdminProductResponse addVariant(String productId, VariantRequest request);

    AdminProductResponse updateVariant(String variantId, VariantRequest request);

    AdminProductResponse deleteVariant(String variantId);

    AdminProductResponse addImage(String productId, ProductImageCreateRequest request);

    AdminProductResponse updateImage(String imageId, ProductImageUpdateRequest request);

    AdminProductResponse deleteImage(String imageId);
}
