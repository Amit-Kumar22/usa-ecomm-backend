package com.biharibazaar.api.catalog.search;

import java.util.List;

/**
 * Matching product ids in result order, plus the total number of matches.
 */
public record ProductSearchResult(List<Long> productIds, long total) {
}
