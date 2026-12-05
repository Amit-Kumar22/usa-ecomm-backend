package com.biharibazaar.api.review.service;

import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.review.domain.ProductReview;
import com.biharibazaar.api.review.domain.ProductReviewPhoto;
import com.biharibazaar.api.review.dto.MyReviewResponse;
import com.biharibazaar.api.review.dto.PublicReviewResponse;
import com.biharibazaar.api.review.dto.ReviewPhotoResponse;
import com.biharibazaar.api.review.repository.ProductReviewPhotoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class ReviewViews {

    static final String PUBLIC_PHOTO_PATH = ApiPaths.PUBLIC + "/review-photos/";
    static final String MY_PHOTO_PATH = ApiPaths.V1 + "/me/review-photos/";

    private final ProductReviewPhotoRepository photoRepository;

    Map<Long, List<ProductReviewPhoto>> photos(Collection<Long> reviewIds) {
        if (reviewIds.isEmpty()) {
            return Map.of();
        }
        return photoRepository.findByReviewIdInOrderByIdAsc(reviewIds).stream()
                .collect(Collectors.groupingBy(ProductReviewPhoto::getReviewId));
    }

    PublicReviewResponse publicView(ProductReview review, List<ProductReviewPhoto> photos) {
        return new PublicReviewResponse(review.getPublicId(), review.getRating(), review.getTitle(), review.getBody(),
                review.getAuthorName(), true, photoViews(photos, PUBLIC_PHOTO_PATH), review.getSubmittedAt());
    }

    MyReviewResponse myView(ProductReview review, Product product, List<ProductReviewPhoto> photos) {
        return new MyReviewResponse(review.getPublicId(), product == null ? null : product.getPublicId(),
                product == null ? null : product.getSlug(), product == null ? null : product.getName(),
                review.getRating(), review.getTitle(), review.getBody(), review.getStatus(), review.getRejectionReason(),
                photoViews(photos, MY_PHOTO_PATH), review.getSubmittedAt(), review.getModeratedAt());
    }

    private static List<ReviewPhotoResponse> photoViews(List<ProductReviewPhoto> photos, String path) {
        return photos == null ? List.of() : photos.stream()
                .map(photo -> new ReviewPhotoResponse(photo.getPublicId(), path + photo.getPublicId())).toList();
    }

    /**
     * "Asha Kumari" becomes "Asha K."; the full name is never published.
     */
    static String authorName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "Customer";
        }
        String[] parts = fullName.strip().split("\\s+");
        String first = parts[0].length() > 40 ? parts[0].substring(0, 40) : parts[0];
        if (parts.length == 1) {
            return first;
        }
        return first + " " + parts[parts.length - 1].substring(0, 1).toUpperCase() + ".";
    }
}
