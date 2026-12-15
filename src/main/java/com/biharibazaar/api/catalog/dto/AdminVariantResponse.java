package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "AdminVariant")
public record AdminVariantResponse(
        String publicId,
        String sku,
        String name,
        int netWeightG,
        int shippingWeightG,
        Integer lengthMm,
        Integer widthMm,
        Integer heightMm,
        MoneyResponse price,
        MoneyResponse compareAtPrice,
        @Schema(description = "INR purchase cost (admin only)") MoneyResponse costPrice,
        String barcode,
        int maxQtyPerOrder,
        int sortOrder,
        boolean active,
        String size,
        String colour,
        String colourHex,
        Instant createdAt,
        Instant updatedAt
) {
}
