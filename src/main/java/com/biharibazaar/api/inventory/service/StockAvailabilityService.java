package com.biharibazaar.api.inventory.service;

import java.util.Collection;
import java.util.Map;

/**
 * Read-only stock availability for the storefront. The catalog depends only on this interface.
 */
public interface StockAvailabilityService {

    /**
     * @return a status for every requested variant id; variants without stock records are OUT_OF_STOCK
     */
    Map<Long, StockStatus> statusByVariantId(Collection<Long> variantIds);
}
