package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.domain.Allergen;
import com.biharibazaar.api.catalog.domain.ProductType;
import com.biharibazaar.api.inventory.service.StockStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Set;

@Schema(name = "ProductDetail")
public record ProductDetailResponse(
        String publicId,
        @Schema(example = "gaya-thekua") String slug,
        @Schema(example = "FOOD") ProductType productType,
        @Schema(example = "Gaya Thekua") String name,
        String shortDescription,
        String description,
        @Schema(example = "Gaya, Bihar") String originPlace,
        @Schema(example = "Handmade in Gaya by a women's self-help group") String originStory,
        String brand,
        boolean veg,
        CategoryRef category,
        List<CategoryRef> breadcrumbs,
        Set<String> tags,
        @Schema(description = "FDA major allergens contained") Set<Allergen> allergens,
        String ingredients,
        NutritionFactsDto nutrition,
        Integer shelfLifeDays,
        String storageInstructions,
        @Schema(example = "IN") String countryOfOrigin,
        boolean fragile,
        String seoTitle,
        String seoDescription,
        List<ImageResponse> images,
        List<VariantResponse> variants,
        @Schema(description = "Best status across variants") StockStatus stockStatus,
        @Schema(description = "Average of approved reviews; the reviews are at /public/catalog/products/{slug}/reviews")
        RatingResponse rating,
        @Schema(description = "APPAREL only: fabric, care, set contents and size chart") ApparelDto apparel
) {

    public ProductDetailResponse withStock(List<VariantResponse> stockedVariants, StockStatus overall) {
        return new ProductDetailResponse(publicId, slug, productType, name, shortDescription, description, originPlace, originStory,
                brand, veg, category, breadcrumbs, tags, allergens, ingredients, nutrition, shelfLifeDays,
                storageInstructions, countryOfOrigin, fragile, seoTitle, seoDescription, images, stockedVariants, overall,
                rating, apparel);
    }

    public ProductDetailResponse withRating(RatingResponse current) {
        return new ProductDetailResponse(publicId, slug, productType, name, shortDescription, description, originPlace, originStory,
                brand, veg, category, breadcrumbs, tags, allergens, ingredients, nutrition, shelfLifeDays,
                storageInstructions, countryOfOrigin, fragile, seoTitle, seoDescription, images, variants, stockStatus,
                current, apparel);
    }
}
