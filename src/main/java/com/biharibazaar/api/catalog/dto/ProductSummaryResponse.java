package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.domain.ProductType;
import com.biharibazaar.api.inventory.service.StockStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Set;

@Schema(name = "ProductSummary", description = "Product card; price is the lowest active variant price")
public record ProductSummaryResponse(
        String publicId,
        @Schema(example = "gaya-thekua") String slug,
        @Schema(example = "FOOD") ProductType productType,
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
        @Schema(description = "Average of approved reviews") RatingResponse rating,
        @Schema(description = "Clothing: sizes of live variants, smallest first", example = "[\"S\",\"M\",\"L\"]")
        List<String> sizes,
        @Schema(description = "Clothing: colours of live variants") List<ColourSwatch> colours
) {

    @Schema(name = "ColourSwatch")
    public record ColourSwatch(@Schema(example = "Maroon") String name, @Schema(example = "#8B1A2B") String hex) {
    }
}
