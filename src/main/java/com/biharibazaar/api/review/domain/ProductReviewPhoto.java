package com.biharibazaar.api.review.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;

import java.util.Objects;

/**
 * A photo uploaded by a customer, encrypted in storage. It is uploaded first and then used in one review.
 */
@Getter
@Entity
@Table(name = "product_review_photos")
public class ProductReviewPhoto extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "review_id")
    private Long reviewId;

    @Column(name = "file_key", nullable = false, length = 255, updatable = false)
    private String fileKey;

    @Column(name = "content_type", nullable = false, length = 32, updatable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private int sizeBytes;

    protected ProductReviewPhoto() {
        // Required by JPA.
    }

    public ProductReviewPhoto(Long userId, String fileKey, String contentType, int sizeBytes) {
        this.userId = Objects.requireNonNull(userId);
        this.fileKey = Objects.requireNonNull(fileKey);
        this.contentType = Objects.requireNonNull(contentType);
        this.sizeBytes = sizeBytes;
    }

    public void useIn(ProductReview review) {
        this.reviewId = Objects.requireNonNull(review.getId());
    }
}
