package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.domain.Allergen;
import com.biharibazaar.api.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Set;

/**
 * Suggested values for the product form. Nothing is saved: the admin checks the values, then creates the
 * product with {@code POST /admin/catalog/products} as usual. Prices, cost, stock and expiry are never
 * suggested. Any field may be null when the AI could not tell.
 */
@Schema(name = "ProductDraftResponse", description = "AI suggestions for the product form; nothing is saved. Field names "
        + "match ProductRequest and VariantRequest. Always review before saving.")
public record ProductDraftResponse(
        ProductType productType,
        String name,
        @Schema(description = "Suggested category publicId, one of the store's active categories") String categoryId,
        String shortDescription,
        String description,
        String originPlace,
        String brand,
        @Schema(description = "Food only") Boolean veg,
        String seoTitle,
        String seoDescription,
        @Schema(description = "Food only; read from a label photo") String ingredients,
        @Schema(description = "Food only; set only when a Nutrition Facts / nutrition label is visible in a photo")
        NutritionFactsDto nutrition,
        @Schema(description = "Food only") Integer shelfLifeDays,
        @Schema(description = "Food only") String storageInstructions,
        @Schema(description = "Suggestion only; confirm before publishing", example = "6204.42") String hsCode,
        Boolean fragile,
        Set<String> tags,
        @Schema(description = "Food only") Set<Allergen> allergens,
        @Schema(description = "Clothing only. sizeChart is never suggested") ApparelDto apparel,
        @Schema(description = "Suggested variants without prices or weights") List<Variant> variants,
        @Schema(description = "Alt text per photo, same order as the request") List<Image> images,
        @Schema(description = "Things the admin should check") List<String> warnings,
        @Schema(example = "gemini / gemini-3.6-flash") String generatedBy
) {

    @Schema(name = "ProductDraftVariant")
    public record Variant(
            @Schema(example = "500 g") String name,
            @Schema(description = "Clothing only", example = "M") String size,
            @Schema(description = "Clothing only", example = "Maroon") String colour,
            @Schema(description = "Clothing only", example = "#8B1A2B") String colourHex
    ) {
    }

    @Schema(name = "ProductDraftImage")
    public record Image(String mediaAssetId, String altText) {
    }
}
