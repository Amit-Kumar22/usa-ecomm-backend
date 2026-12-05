package com.biharibazaar.api.review.dto;

import com.biharibazaar.api.review.domain.ReviewStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "MyReview", description = "One of your reviews, in any status")
public record MyReviewResponse(
        String reviewId,
        String productId,
        String productSlug,
        String productName,
        int rating,
        String title,
        String body,
        @Schema(description = "PENDING until moderated; only APPROVED reviews are public") ReviewStatus status,
        @Schema(description = "Why it was not published") String rejectionReason,
        List<ReviewPhotoResponse> photos,
        Instant submittedAt,
        Instant moderatedAt
) {
}
