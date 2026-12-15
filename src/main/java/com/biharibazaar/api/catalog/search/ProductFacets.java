package com.biharibazaar.api.catalog.search;

import java.util.List;

/**
 * Filter choices for the storefront: each value with the number of matching products.
 *
 * @param sizes   clothing sizes, smallest first
 * @param colours colours with their swatch, most products first
 * @param fabrics fabrics, most products first
 */
public record ProductFacets(List<Value> sizes, List<Value> colours, List<Value> fabrics) {

    public static final ProductFacets EMPTY = new ProductFacets(List.of(), List.of(), List.of());

    /**
     * @param hex swatch colour, only for colours
     */
    public record Value(String value, String hex, long count) {
    }
}
