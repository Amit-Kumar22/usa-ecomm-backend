package com.biharibazaar.api.inventory.dto;

import com.biharibazaar.api.inventory.service.StockStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

@Schema(name = "StockSummary", description = "Per-SKU totals over active warehouses")
public record StockSummaryResponse(
        String variantId,
        String sku,
        String productName,
        String variantName,
        @Schema(description = "Good stock on hand, including reserved") long onHand,
        long reserved,
        long damaged,
        @Schema(description = "Free stock in sellable batches") long sellable,
        int lowStockThreshold,
        StockStatus stockStatus,
        @Schema(description = "Earliest expiry among sellable batches") LocalDate nextExpiry
) {
}
