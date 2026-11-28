package com.biharibazaar.api.catalog.search;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum ProductSort {
    /** Full-text relevance; only meaningful with a query. */
    RELEVANCE("relevance"),
    POPULAR("popular"),
    NEWEST("newest"),
    PRICE_ASC("price_asc"),
    PRICE_DESC("price_desc"),
    /** Manual order of a collection; only meaningful with a collection filter. */
    FEATURED("featured");

    private final String parameter;

    ProductSort(String parameter) {
        this.parameter = parameter;
    }

    public String parameter() {
        return parameter;
    }

    public static Optional<ProductSort> fromParameter(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        String normalized = value.strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(sort -> sort.parameter.equals(normalized)).findFirst();
    }
}
