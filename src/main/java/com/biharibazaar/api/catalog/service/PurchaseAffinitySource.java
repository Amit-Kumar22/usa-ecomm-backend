package com.biharibazaar.api.catalog.service;

import java.util.List;

/**
 * Which products customers buy together. Implemented by the order module from paid orders.
 */
public interface PurchaseAffinitySource {

    /**
     * Other products found in paid orders that contain {@code productId}, most often first.
     */
    List<Long> boughtWith(Long productId, int limit);
}
