package com.biharibazaar.api.review.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.review.domain.ProductReview;
import com.biharibazaar.api.review.domain.ReviewStatus;
import com.biharibazaar.api.review.repository.ProductReviewRepository;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * "Was this review helpful?" One vote per customer and review; voting twice changes nothing.
 */
@Service
@RequiredArgsConstructor
public class ReviewVoteService {

    private final ProductReviewRepository reviewRepository;
    private final UserLookup userLookup;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    @Transactional
    public void markHelpful(String userPublicId, String reviewId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        ProductReview review = requirePublic(reviewId);
        if (review.getUserId().equals(user.getId())) {
            throw new BusinessRuleException("You cannot vote for your own review.");
        }
        jdbc.update("INSERT IGNORE INTO review_helpful_votes (review_id, user_id, created_at) VALUES (?, ?, ?)",
                review.getId(), user.getId(), Timestamp.from(Instant.now(clock)));
        recount(review.getId());
    }

    @Transactional
    public void unmarkHelpful(String userPublicId, String reviewId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        ProductReview review = requirePublic(reviewId);
        jdbc.update("DELETE FROM review_helpful_votes WHERE review_id = ? AND user_id = ?", review.getId(), user.getId());
        recount(review.getId());
    }

    /**
     * Review ids of this product the caller found helpful, to show the button as pressed.
     */
    @Transactional(readOnly = true)
    public List<String> myHelpfulReviewIds(String userPublicId, String productSlug) {
        User user = userLookup.requireActiveCaller(userPublicId);
        return jdbc.queryForList("""
                SELECT r.public_id FROM review_helpful_votes v
                JOIN product_reviews r ON r.id = v.review_id
                JOIN products p ON p.id = r.product_id
                WHERE v.user_id = ? AND p.slug = ? AND r.deleted_at IS NULL
                ORDER BY r.id""", String.class, user.getId(), productSlug);
    }

    private ProductReview requirePublic(String reviewId) {
        return reviewRepository.findByPublicId(reviewId)
                .filter(review -> review.getStatus() == ReviewStatus.APPROVED && review.getDeletedAt() == null)
                .orElseThrow(() -> NotFoundException.of("Review", reviewId));
    }

    private void recount(Long reviewId) {
        jdbc.update("UPDATE product_reviews SET helpful_count = "
                + "(SELECT COUNT(*) FROM review_helpful_votes WHERE review_id = ?) WHERE id = ?", reviewId, reviewId);
    }
}
