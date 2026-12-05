package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.inventory.service.StockStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Set;

@Schema(name = "ProductSummary", description = "Product card; price is the lowest active variant price")
public record ProductSummaryResponse(
        String publicId,
        @Schema(example = "gaya-thekua") String slug,
        @Schema(example = "Gaya Thekua") String name,
        String shortDescription,
        String imageUrl,
        @Schema(example = "true") boolean veg,
        MoneyResponse price,
        MoneyResponse compareAtPrice,
        @Schema(description = "Variant with the lowest price") String defaultVariantId,
        @Schema(example = "500 g") String defaultVariantName,
        @Schema(example = "2") int variantCount,
        @Schema(example = "IN_STOCK") StockStatus stockStatus,
        Set<String> tags,
        @Schema(description = "Average of approved reviews") RatingResponse rating
) {
}
