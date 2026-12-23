package com.biharibazaar.api.review.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "PublicReview")
public record PublicReviewResponse(
        String reviewId,
        @Schema(example = "5") int rating,
        String title,
        String body,
        @Schema(example = "Asha K.") String authorName,
        @Schema(description = "Always true: only customers who received the product can review it")
        boolean verifiedPurchase,
        List<ReviewPhotoResponse> photos,
        @Schema(description = "Customers who found this review helpful", example = "3") int helpfulCount,
        Instant submittedAt
) {
}
