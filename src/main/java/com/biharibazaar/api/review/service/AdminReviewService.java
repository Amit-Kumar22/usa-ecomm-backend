package com.biharibazaar.api.review.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.issue.service.PhotoFile;
import com.biharibazaar.api.review.domain.ReviewStatus;
import com.biharibazaar.api.review.dto.AdminReviewResponse;
import com.biharibazaar.api.review.dto.RejectReviewRequest;

public interface AdminReviewService {

    /**
     * @param productId product publicId, or null for all
     */
    PageResponse<AdminReviewResponse> list(ReviewStatus status, String productId, Integer rating, int page, int size);

    AdminReviewResponse get(String reviewId);

    PhotoFile photo(String reviewId, String photoId);

    /**
     * Publishes the review and counts it in the product's rating. Approving an approved review changes nothing.
     */
    AdminReviewResponse approve(String reviewId);

    /**
     * Hides the review; the author sees the reason and may edit it.
     */
    AdminReviewResponse reject(String reviewId, RejectReviewRequest request);
}
