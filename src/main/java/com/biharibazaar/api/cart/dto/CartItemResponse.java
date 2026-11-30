package com.biharibazaar.api.cart.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "CartItem")
public record CartItemResponse(
        @Schema(description = "Variant publicId; use it to update or remove this line") String variantId,
        @Schema(example = "THK-500G") String sku,
        String productId,
        @Schema(example = "gaya-thekua") String productSlug,
        @Schema(example = "Gaya Thekua") String productName,
        @Schema(example = "500 g") String variantName,
        String imageUrl,
        @Schema(example = "2") int quantity,
        @Schema(description = "Current price, checked on every read") MoneyResponse unitPrice,
        @Schema(description = "Set only when PRICE_CHANGED: the price the shopper last accepted") MoneyResponse previousUnitPrice,
        MoneyResponse compareAtPrice,
        MoneyResponse lineTotal,
        @Schema(description = "Most that can be ordered now: the smaller of the per-order limit and live stock", example = "10")
        int maxQuantity,
        @Schema(description = "Empty when the line is fine", example = "[\"PRICE_CHANGED\"]") List<CartIssue> issues
) {
}
