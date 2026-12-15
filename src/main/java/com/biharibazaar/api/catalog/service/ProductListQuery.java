package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.domain.Gender;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Query parameters of {@code GET /public/catalog/products}.
 */
public record ProductListQuery(
        @Schema(description = "Full-text search, prefix matching", example = "thekua") @Size(max = 100) String q,
        @Schema(description = "Category slug; includes sub-categories", example = "sweets-snacks") @Size(max = 100) String category,
        @Schema(description = "Collection slug", example = "chhath-special") @Size(max = 100) String collection,
        @Schema(description = "USD", example = "5.00") @DecimalMin("0.00") @Digits(integer = 6, fraction = 2) BigDecimal minPrice,
        @Schema(description = "USD", example = "25.00") @DecimalMin("0.00") @Digits(integer = 6, fraction = 2) BigDecimal maxPrice,
        @Schema(description = "Match any tag", example = "chhath") @Size(max = 10) Set<@Size(max = 40) String> tags,
        Boolean veg,
        @Schema(description = "Only products with stock") Boolean inStock,
        @Schema(description = "food | apparel", example = "apparel")
        @Pattern(regexp = "^(food|apparel)$", message = "must be food or apparel") String type,
        @Schema(description = "Clothing sizes, match any", example = "M") @Size(max = 20) Set<@Size(max = 20) String> sizes,
        @Schema(description = "Colours, match any", example = "Maroon") @Size(max = 20) Set<@Size(max = 40) String> colours,
        @Schema(description = "Fabrics, match any", example = "Silk") @Size(max = 10) Set<@Size(max = 80) String> fabrics,
        @Schema(example = "WOMEN") Gender gender,
        @Schema(description = "relevance | popular | newest | price_asc | price_desc | featured", example = "popular")
        @Pattern(regexp = "^(relevance|popular|newest|price_asc|price_desc|featured)$",
                message = "must be one of relevance, popular, newest, price_asc, price_desc, featured")
        String sort,
        @Schema(example = "0") @Min(0) @Max(10000) Integer page,
        @Schema(example = "20") @Min(1) @Max(100) Integer size
) {
}
