package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.domain.Allergen;
import com.biharibazaar.api.catalog.domain.ProductStatus;
import com.biharibazaar.api.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.Set;

@Schema(name = "AdminProduct")
public record AdminProductResponse(
        String publicId,
        String slug,
        String name,
        ProductStatus status,
        ProductType productType,
        String categoryId,
        String categoryName,
        String shortDescription,
        String description,
        String originPlace,
        String originStory,
        String brand,
        boolean veg,
        String seoTitle,
        String seoDescription,
        String ingredients,
        NutritionFactsDto nutrition,
        Integer shelfLifeDays,
        String storageInstructions,
        String countryOfOrigin,
        String hsCode,
        boolean fragile,
        Set<String> tags,
        Set<Allergen> allergens,
        @Schema(description = "APPAREL only") ApparelDto apparel,
        int popularityScore,
        Instant publishedAt,
        List<AdminVariantResponse> variants,
        List<AdminImageResponse> images,
        Instant createdAt,
        Instant updatedAt
) {
}
