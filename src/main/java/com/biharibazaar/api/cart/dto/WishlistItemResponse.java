package com.biharibazaar.api.cart.dto;

import com.biharibazaar.api.catalog.dto.ProductSummaryResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "WishlistItem")
public record WishlistItemResponse(
        ProductSummaryResponse product,
        @Schema(description = "False when the product is currently not on sale") boolean available,
        Instant addedAt
) {
}
