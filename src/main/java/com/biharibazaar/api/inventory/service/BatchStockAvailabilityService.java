package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.inventory.config.InventoryProperties;
import com.biharibazaar.api.inventory.domain.VariantInventorySetting;
import com.biharibazaar.api.inventory.repository.StockBatchRepository;
import com.biharibazaar.api.inventory.repository.VariantInventorySettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Storefront stock status from batches: sellable = sum(qty_available - qty_reserved) over QC-passed,
 * active batches with enough shelf life left at delivery. Zero is OUT_OF_STOCK, up to the variant's
 * low-stock threshold is LOW_STOCK, more is IN_STOCK.
 */
@Service
@RequiredArgsConstructor
public class BatchStockAvailabilityService implements StockAvailabilityService {

    private final StockBatchRepository batchRepository;
    private final VariantInventorySettingRepository settingRepository;
    private final SellabilityPolicy sellabilityPolicy;
    private final InventoryProperties properties;

    @Override
    @Transactional(readOnly = true)
    public Map<Long, StockStatus> statusByVariantId(Collection<Long> variantIds) {
        Map<Long, StockStatus> result = new HashMap<>();
        if (variantIds.isEmpty()) {
            return result;
        }
        Map<Long, Long> sellable = sellableQuantities(variantIds);
        Map<Long, Integer> thresholds = settingRepository.findAllById(variantIds).stream()
                .collect(Collectors.toMap(VariantInventorySetting::getVariantId, VariantInventorySetting::getLowStockThreshold));
        for (Long variantId : variantIds) {
            long available = sellable.getOrDefault(variantId, 0L);
            int threshold = thresholds.getOrDefault(variantId, properties.defaultLowStockThreshold());
            result.put(variantId, classify(available, threshold));
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> sellableQuantities(Collection<Long> variantIds) {
        if (variantIds.isEmpty()) {
            return Map.of();
        }
        return batchRepository.sellableByVariant(variantIds, sellabilityPolicy.cutoffDate()).stream()
                .collect(Collectors.toMap(StockBatchRepository.VariantSellable::getVariantId,
                        row -> row.getSellable() == null ? 0L : row.getSellable()));
    }

    public static StockStatus classify(long available, int threshold) {
        if (available <= 0) {
            return StockStatus.OUT_OF_STOCK;
        }
        return available <= threshold ? StockStatus.LOW_STOCK : StockStatus.IN_STOCK;
    }
}
