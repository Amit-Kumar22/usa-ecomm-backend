package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Schema(name = "Rating", description = "Approved customer reviews")
public record RatingResponse(
        @Schema(description = "Average stars, one decimal; null without reviews", example = "4.6") BigDecimal average,
        @Schema(example = "27") int count
) {

    public static final RatingResponse NONE = new RatingResponse(null, 0);

    public static RatingResponse of(int count, int sum) {
        if (count == 0) {
            return NONE;
        }
        return new RatingResponse(BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(count), 1, RoundingMode.HALF_UP), count);
    }
}
