package com.biharibazaar.api.stockalert.dto;

import com.biharibazaar.api.inventory.service.StockStatus;
import com.biharibazaar.api.stockalert.domain.StockAlertStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "StockAlert")
public record StockAlertResponse(
        String alertId,
        String variantId,
        String sku,
        String productId,
        @Schema(example = "gaya-thekua") String productSlug,
        @Schema(example = "Gaya Thekua") String productName,
        @Schema(example = "500 g") String variantName,
        String imageUrl,
        @Schema(description = "ACTIVE until we tell you, then NOTIFIED") StockAlertStatus status,
        @Schema(description = "Current availability") StockStatus stockStatus,
        Instant createdAt,
        Instant notifiedAt
) {
}
