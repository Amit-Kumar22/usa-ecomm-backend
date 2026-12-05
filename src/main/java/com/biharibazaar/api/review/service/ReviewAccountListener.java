package com.biharibazaar.api.review.service;

import com.biharibazaar.api.media.storage.PrivateFileStore;
import com.biharibazaar.api.review.domain.ProductReview;
import com.biharibazaar.api.review.domain.ProductReviewPhoto;
import com.biharibazaar.api.review.repository.ProductReviewPhotoRepository;
import com.biharibazaar.api.review.repository.ProductReviewRepository;
import com.biharibazaar.api.common.tx.AfterCommit;
import com.biharibazaar.api.user.domain.UserAccessRevokedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A deleted account's reviews and photos are removed, and the products' ratings counted again.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReviewAccountListener {

    private final ProductReviewRepository reviewRepository;
    private final ProductReviewPhotoRepository photoRepository;
    private final ReviewStats stats;
    private final PrivateFileStore files;
    private final Clock clock;

    @EventListener
    public void onAccessRevoked(UserAccessRevokedEvent event) {
        if (event.cause() != UserAccessRevokedEvent.Cause.DELETED) {
            return;
        }
        Long userId = event.user().getId();
        Instant now = Instant.now(clock);
        List<ProductReview> reviews = reviewRepository.findByUserIdAndDeletedAtIsNull(userId);
        Set<Long> rated = reviews.stream().filter(ProductReview::isPublic).map(ProductReview::getProductId)
                .collect(Collectors.toSet());
        reviews.forEach(review -> review.delete(now));
        List<ProductReviewPhoto> photos = photoRepository.findByUserId(userId);
        photoRepository.deleteAll(photos);
        reviewRepository.flush();
        rated.stream().sorted().forEach(stats::refresh);
        List<String> keys = photos.stream().map(ProductReviewPhoto::getFileKey).toList();
        AfterCommit.run(() -> keys.forEach(key -> {
            try {
                files.delete(key);
            } catch (RuntimeException ex) {
                log.warn("Could not delete review photo {}", key, ex);
            }
        }));
    }
}
