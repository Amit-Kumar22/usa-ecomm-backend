package com.biharibazaar.api.review.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.issue.service.PhotoFile;
import com.biharibazaar.api.review.dto.MyReviewResponse;
import com.biharibazaar.api.review.dto.ReviewEligibilityResponse;
import com.biharibazaar.api.review.dto.ReviewPhotoResponse;
import com.biharibazaar.api.review.dto.ReviewRequest;
import com.biharibazaar.api.review.dto.ReviewableProductResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Reviews written by the signed-in customer. Only verified buyers, with a delivered order containing the
 * product, can review it; every new or changed review waits for moderation.
 */
public interface ReviewService {

    PageResponse<MyReviewResponse> mine(String userPublicId, int page, int size);

    List<ReviewableProductResponse> reviewable(String userPublicId);

    ReviewEligibilityResponse eligibility(String userPublicId, String productPublicId);

    ReviewPhotoResponse uploadPhoto(String userPublicId, MultipartFile file);

    PhotoFile photo(String userPublicId, String photoPublicId);

    MyReviewResponse create(String userPublicId, ReviewRequest request);

    MyReviewResponse update(String userPublicId, String reviewPublicId, ReviewRequest request);

    void delete(String userPublicId, String reviewPublicId);
}
