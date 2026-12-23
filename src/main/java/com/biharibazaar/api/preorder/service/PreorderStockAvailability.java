package com.biharibazaar.api.preorder.service;

import com.biharibazaar.api.inventory.service.BatchStockAvailabilityService;
import com.biharibazaar.api.inventory.service.StockAvailabilityService;
import com.biharibazaar.api.inventory.service.StockStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Lets the cart and checkout sell pre-order units of a variant with no stock. The stock status stays as it is,
 * so the catalog still shows OUT_OF_STOCK and back-in-stock alerts are not affected.
 */
@Primary
@Service
@RequiredArgsConstructor
public class PreorderStockAvailability implements StockAvailabilityService {

    private final BatchStockAvailabilityService stock;
    private final PreorderCapacity capacity;

    @Override
    public Map<Long, StockStatus> statusByVariantId(Collection<Long> variantIds) {
        return stock.statusByVariantId(variantIds);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> sellableQuantities(Collection<Long> variantIds) {
        Map<Long, Long> sellable = new HashMap<>(stock.sellableQuantities(variantIds));
        capacity.remaining(variantIds.stream().filter(id -> sellable.getOrDefault(id, 0L) <= 0).toList())
                .forEach((variantId, remaining) -> {
                    if (remaining > 0) {
                        sellable.put(variantId, remaining);
                    }
                });
        return sellable;
    }
}
