package com.biharibazaar.api.review.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.Map;

@Schema(name = "RatingSummary")
public record RatingSummaryResponse(
        @Schema(description = "Average of approved reviews, one decimal; null without reviews", example = "4.6")
        BigDecimal average,
        @Schema(example = "27") int count,
        @Schema(description = "Approved reviews per star rating, keys 1 to 5", example = "{\"5\":20,\"4\":5,\"3\":1,\"2\":1,\"1\":0}")
        Map<Integer, Integer> distribution
) {
}
