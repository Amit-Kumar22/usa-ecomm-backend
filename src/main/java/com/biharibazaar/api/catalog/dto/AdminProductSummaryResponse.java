package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.domain.ProductStatus;
import com.biharibazaar.api.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "AdminProductSummary")
public record AdminProductSummaryResponse(
        String publicId,
        String slug,
        String name,
        ProductStatus status,
        ProductType productType,
        String categoryName,
        int variantCount,
        MoneyResponse minPrice,
        Instant updatedAt
) {
}
