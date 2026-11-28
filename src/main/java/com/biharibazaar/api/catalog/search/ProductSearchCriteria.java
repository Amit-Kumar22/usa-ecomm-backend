package com.biharibazaar.api.catalog.search;

import java.util.Set;

/**
 * Storefront product query. Null fields mean "no filter". Only ACTIVE products in visible
 * categories with at least one live variant are ever returned.
 *
 * @param query          free text
 * @param categoryIds    category and descendants to include
 * @param minPriceMinor  lowest variant price, USD cents, inclusive
 * @param maxPriceMinor  lowest variant price, USD cents, inclusive
 * @param tags           match any of these tags
 * @param inStockOnly    at least one variant with available stock
 * @param collectionId   restrict to a collection
 */
public record ProductSearchCriteria(
        String query,
        Set<Long> categoryIds,
        Long minPriceMinor,
        Long maxPriceMinor,
        Set<String> tags,
        Boolean veg,
        boolean inStockOnly,
        Long collectionId,
        ProductSort sort
) {

    public static ProductSearchCriteria all(ProductSort sort) {
        return new ProductSearchCriteria(null, null, null, null, null, null, false, null, sort);
    }

    public static ProductSearchCriteria inCollection(Long collectionId) {
        return new ProductSearchCriteria(null, null, null, null, null, null, false, collectionId, ProductSort.FEATURED);
    }
}
