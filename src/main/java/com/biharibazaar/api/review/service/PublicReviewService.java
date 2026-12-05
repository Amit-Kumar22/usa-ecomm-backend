package com.biharibazaar.api.review.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.issue.service.PhotoFile;
import com.biharibazaar.api.review.dto.PublicReviewResponse;
import com.biharibazaar.api.review.dto.RatingSummaryResponse;

/**
 * Approved reviews, for everyone.
 */
public interface PublicReviewService {

    PageResponse<PublicReviewResponse> list(String productSlug, Integer rating, ReviewSort sort, int page, int size);

    RatingSummaryResponse rating(String productSlug);

    PhotoFile photo(String photoPublicId);
}
