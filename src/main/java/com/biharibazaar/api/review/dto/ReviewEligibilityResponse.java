package com.biharibazaar.api.review.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "ReviewEligibility")
public record ReviewEligibilityResponse(
        String productId,
        @Schema(description = "True when a new review can be written") boolean eligible,
        @Schema(description = "NOT_DELIVERED (no delivered order with this product) or ALREADY_REVIEWED; null when eligible")
        String reason,
        @Schema(description = "Your existing review, which you can edit instead") String reviewId
) {
}
