package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.inventory.service.StockStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "ProductVariant")
public record VariantResponse(
        String publicId,
        @Schema(example = "THK-500G") String sku,
        @Schema(example = "500 g") String name,
        @Schema(example = "500") int netWeightG,
        MoneyResponse price,
        MoneyResponse compareAtPrice,
        @Schema(example = "10") int maxQtyPerOrder,
        @Schema(example = "IN_STOCK") StockStatus stockStatus,
        @Schema(description = "Clothing only", example = "M") String size,
        @Schema(description = "Clothing only", example = "Maroon") String colour,
        @Schema(description = "Clothing only", example = "#8B1A2B") String colourHex
) {

    public VariantResponse withStockStatus(StockStatus status) {
        return new VariantResponse(publicId, sku, name, netWeightG, price, compareAtPrice, maxQtyPerOrder, status, size, colour,
                colourHex);
    }
}
