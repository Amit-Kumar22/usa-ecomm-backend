package com.biharibazaar.api.pricealert.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.pricealert.domain.PriceAlertStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "PriceAlert")
public record PriceAlertResponse(
        String alertId,
        String variantId,
        String productId,
        String productSlug,
        String productName,
        String variantName,
        String imageUrl,
        @Schema(description = "Price when the alert was set") MoneyResponse referencePrice,
        @Schema(description = "Null means any drop") MoneyResponse targetPrice,
        MoneyResponse currentPrice,
        PriceAlertStatus status,
        Instant createdAt,
        Instant notifiedAt
) {
}
