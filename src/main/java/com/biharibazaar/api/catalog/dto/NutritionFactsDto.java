package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

@Schema(name = "NutritionFacts", description = "Per serving, as on the US FDA Nutrition Facts panel. Masses in milligrams (1.5 g = 1500).")
public record NutritionFactsDto(
        @Schema(example = "2 pieces (30 g)") @Size(max = 64) String servingSize,
        @Schema(example = "About 8") @Size(max = 32) String servingsPerContainer,
        @Schema(example = "140") @PositiveOrZero Integer caloriesKcal,
        @Schema(example = "6000") @PositiveOrZero Integer totalFatMg,
        @Schema(example = "3500") @PositiveOrZero Integer saturatedFatMg,
        @Schema(example = "0") @PositiveOrZero Integer transFatMg,
        @Schema(example = "10") @PositiveOrZero Integer cholesterolMg,
        @Schema(example = "45") @PositiveOrZero Integer sodiumMg,
        @Schema(example = "20000") @PositiveOrZero Integer totalCarbohydrateMg,
        @Schema(example = "1000") @PositiveOrZero Integer dietaryFiberMg,
        @Schema(example = "9000") @PositiveOrZero Integer totalSugarsMg,
        @Schema(example = "8000") @PositiveOrZero Integer addedSugarsMg,
        @Schema(example = "2000") @PositiveOrZero Integer proteinMg
) {
}
