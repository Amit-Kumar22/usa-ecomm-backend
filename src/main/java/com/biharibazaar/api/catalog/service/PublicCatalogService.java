package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.dto.CategoryNodeResponse;
import com.biharibazaar.api.catalog.dto.HomeFeedResponse;
import com.biharibazaar.api.catalog.dto.ProductDetailResponse;
import com.biharibazaar.api.catalog.dto.ProductFiltersResponse;
import com.biharibazaar.api.catalog.dto.ProductSummaryResponse;
import com.biharibazaar.api.common.web.PageResponse;

import java.util.List;

/**
 * Storefront catalog reads. Only ACTIVE products in visible categories are returned; cost prices
 * never appear.
 */
public interface PublicCatalogService {

    List<CategoryNodeResponse> categoryTree();

    PageResponse<ProductSummaryResponse> listProducts(ProductListQuery query);

    ProductFiltersResponse filters(ProductListQuery query);

    ProductDetailResponse productBySlug(String slug);

    List<ProductSummaryResponse> relatedProducts(String slug);

    /**
     * Products often bought with this one, from paid orders. May be empty for new products.
     */
    List<ProductSummaryResponse> boughtTogether(String slug);

    HomeFeedResponse homeFeed();
}
