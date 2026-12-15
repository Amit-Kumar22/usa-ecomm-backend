package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.domain.Allergen;
import com.biharibazaar.api.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.Set;

@Schema(name = "ProductRequest", description = "Create or replace a product. New products start as DRAFT.")
public record ProductRequest(
        @Schema(example = "Gaya Thekua") @NotBlank @Size(max = 160) String name,
        @Schema(description = "Generated from the name when omitted", example = "gaya-thekua") @Size(max = 80) String slug,
        @Schema(description = "Category publicId") @NotBlank String categoryId,
        @Schema(example = "Crunchy jaggery-wheat cookies, fried in ghee") @Size(max = 500) String shortDescription,
        @Size(max = 20000) String description,
        @Schema(example = "Gaya, Bihar") @Size(max = 120) String originPlace,
        @Size(max = 5000) String originStory,
        @Schema(example = "Didi Kitchen") @Size(max = 120) String brand,
        @Schema(example = "true") Boolean veg,
        @Size(max = 160) String seoTitle,
        @Size(max = 320) String seoDescription,
        @Schema(example = "Whole wheat flour, jaggery, ghee (milk), coconut, fennel, cardamom") @Size(max = 5000) String ingredients,
        @Valid NutritionFactsDto nutrition,
        @Schema(example = "60") @Positive @Max(3650) Integer shelfLifeDays,
        @Schema(example = "Store in a cool, dry place. Keep airtight after opening.") @Size(max = 500) String storageInstructions,
        @Schema(description = "HS code, 6-10 digits; dots allowed", example = "1905.90")
        @Pattern(regexp = "^\\d{4}\\.?\\d{2}(\\.?\\d{2}){0,2}$", message = "must be a 6-10 digit HS code, e.g. 1905.90")
        String hsCode,
        @Schema(example = "true") Boolean fragile,
        @Schema(example = "[\"thekua\",\"chhath\",\"sweets\"]") @Size(max = 20) Set<@NotBlank @Size(max = 40) String> tags,
        @Schema(example = "[\"WHEAT\",\"MILK\"]") Set<Allergen> allergens,
        @Schema(description = "New products: FOOD when omitted. Updates: omit to keep the current type. Food fields are "
                + "cleared for APPAREL and clothing fields for FOOD", example = "FOOD") ProductType productType,
        @Schema(description = "APPAREL only. On update, omit to keep the current clothing details") @Valid ApparelDto apparel
) {
}
