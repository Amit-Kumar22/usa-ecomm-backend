package com.biharibazaar.api.catalog.search;

import com.biharibazaar.api.catalog.domain.Gender;
import com.biharibazaar.api.catalog.domain.ProductType;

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
 * @param productType    food or clothing
 * @param sizes          clothing sizes, lower case, match any
 * @param colours        colours, lower case, match any
 * @param fabrics        fabrics, lower case, match any
 * @param gender         who the clothing is for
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
        ProductSort sort,
        ProductType productType,
        Set<String> sizes,
        Set<String> colours,
        Set<String> fabrics,
        Gender gender
) {

    public static ProductSearchCriteria all(ProductSort sort) {
        return new ProductSearchCriteria(null, null, null, null, null, null, false, null, sort, null, null, null, null, null);
    }

    public static ProductSearchCriteria inCollection(Long collectionId) {
        return new ProductSearchCriteria(null, null, null, null, null, null, false, collectionId, ProductSort.FEATURED, null,
                null, null, null, null);
    }
}
