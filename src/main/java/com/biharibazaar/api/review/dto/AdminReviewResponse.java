package com.biharibazaar.api.review.dto;

import com.biharibazaar.api.review.domain.ReviewStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "AdminReview")
public record AdminReviewResponse(
        String reviewId,
        String productId,
        String productSlug,
        String productName,
        @Schema(description = "Customer publicId") String userId,
        String authorName,
        @Schema(description = "The delivered order that proves the purchase") String orderId,
        String orderNumber,
        int rating,
        String title,
        String body,
        ReviewStatus status,
        String rejectionReason,
        @Schema(description = "Load each one with GET /admin/reviews/{reviewId}/photos/{photoId}") List<String> photoIds,
        String moderatedBy,
        Instant moderatedAt,
        Instant submittedAt,
        boolean deleted
) {
}
