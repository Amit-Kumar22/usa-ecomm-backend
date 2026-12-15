package com.biharibazaar.api.catalog.search;

/**
 * Finds storefront products. The MySQL implementation ({@link MysqlProductSearchService}) uses a
 * FULLTEXT index; a Meilisearch or Elasticsearch implementation can replace it without changing callers,
 * because results are product ids that the catalog service hydrates.
 */
public interface ProductSearchService {

    ProductSearchResult search(ProductSearchCriteria criteria, int page, int size);

    /**
     * Products similar to {@code productId}: same category first, then shared tags, then popularity.
     */
    ProductSearchResult related(Long productId, Long categoryId, int limit);

    /**
     * Sizes, colours and fabrics among the products matching the criteria, ignoring the size, colour
     * and fabric filters themselves.
     */
    ProductFacets facets(ProductSearchCriteria criteria);
}
