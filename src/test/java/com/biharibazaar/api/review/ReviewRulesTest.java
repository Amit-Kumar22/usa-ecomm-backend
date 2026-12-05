package com.biharibazaar.api.review;

import com.biharibazaar.api.catalog.dto.RatingResponse;
import com.biharibazaar.api.review.domain.ProductReview;
import com.biharibazaar.api.review.domain.ReviewStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReviewRulesTest {

    private static final Instant NOW = Instant.parse("2026-11-28T00:00:00Z");

    @Test
    void averageIsRoundedToOneDecimal() {
        assertThat(RatingResponse.of(0, 0)).isEqualTo(RatingResponse.NONE);
        assertThat(RatingResponse.of(3, 13).average()).isEqualByComparingTo(new BigDecimal("4.3"));
        assertThat(RatingResponse.of(2, 9).average()).isEqualByComparingTo(new BigDecimal("4.5"));
    }

    @Test
    void editingSendsAReviewBackToModeration() {
        ProductReview review = new ProductReview(1L, 2L, 3L, new ProductReview.Content(5, "Great", "Crisp"), "Asha K.", NOW);
        assertThat(review.getStatus()).isEqualTo(ReviewStatus.PENDING);
        review.approve("admin", NOW);
        assertThat(review.isPublic()).isTrue();

        review.write(3L, new ProductReview.Content(4, "Good", "Still crisp"), "Asha K.", NOW.plusSeconds(60));

        assertThat(review.getStatus()).isEqualTo(ReviewStatus.PENDING);
        assertThat(review.isPublic()).isFalse();
        assertThat(review.getModeratedBy()).isNull();
    }

    @Test
    void rejectedAndDeletedReviewsAreNotPublic() {
        ProductReview review = new ProductReview(1L, 2L, 3L, new ProductReview.Content(1, "Bad", "Stale"), "Asha K.", NOW);
        review.reject("admin", "Personal data", NOW);
        assertThat(review.isPublic()).isFalse();
        assertThat(review.getRejectionReason()).isEqualTo("Personal data");

        review.approve("admin", NOW);
        review.delete(NOW);
        assertThat(review.isPublic()).isFalse();
    }

    @Test
    void ratingMustBeOneToFive() {
        assertThatThrownBy(() -> new ProductReview(1L, 2L, 3L, new ProductReview.Content(6, "x", "y"), "A", NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
