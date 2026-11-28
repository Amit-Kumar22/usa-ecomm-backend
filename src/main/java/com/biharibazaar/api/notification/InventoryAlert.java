package com.biharibazaar.api.notification;

import java.time.LocalDate;
import java.util.List;

/**
 * Daily inventory digest for administrators.
 */
public record InventoryAlert(LocalDate date, List<LowStockItem> lowStock, List<ExpiringBatch> nearExpiry) {

    public boolean isEmpty() {
        return lowStock.isEmpty() && nearExpiry.isEmpty();
    }

    public record LowStockItem(String sku, String productName, String variantName, long sellable, int threshold) {
    }

    public record ExpiringBatch(String sku, String productName, String batchNo, LocalDate expiryDate, long daysToExpiry,
                                int qtyFree) {
    }
}
