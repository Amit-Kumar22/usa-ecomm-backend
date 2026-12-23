package com.biharibazaar.api.review.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;

/**
 * A verified buyer's review of a product. Every change by its author sends it back to moderation.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "product_reviews")
public class ProductReview extends BaseEntity {

    @Column(name = "product_id", nullable = false, updatable = false)
    private Long productId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "rating", nullable = false)
    private int rating;

    @Column(name = "title", nullable = false, length = 120)
    private String title;

    @Column(name = "body", nullable = false, length = 4000)
    private String body;

    @Column(name = "author_name", nullable = false, length = 80)
    private String authorName;

    /** Kept up to date by {@code ReviewVoteService}; never written through the entity. */
    @Column(name = "helpful_count", nullable = false, insertable = false, updatable = false)
    private int helpfulCount;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 16)
    private ReviewStatus status;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(name = "moderated_by", length = 64)
    private String moderatedBy;

    @Column(name = "moderated_at")
    private Instant moderatedAt;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected ProductReview() {
        // Required by JPA.
    }

    public ProductReview(Long productId, Long userId, Long orderId, Content content, String authorName, Instant now) {
        this.productId = Objects.requireNonNull(productId);
        this.userId = Objects.requireNonNull(userId);
        write(orderId, content, authorName, now);
    }

    /**
     * The author changed it, or wrote it again after deleting it.
     */
    public void write(Long newOrderId, Content content, String newAuthorName, Instant now) {
        if (content.rating() < 1 || content.rating() > 5) {
            throw new IllegalArgumentException("Rating must be 1 to 5");
        }
        this.orderId = Objects.requireNonNull(newOrderId);
        this.rating = content.rating();
        this.title = Objects.requireNonNull(content.title());
        this.body = Objects.requireNonNull(content.body());
        this.authorName = Objects.requireNonNull(newAuthorName);
        this.status = ReviewStatus.PENDING;
        this.rejectionReason = null;
        this.moderatedBy = null;
        this.moderatedAt = null;
        this.submittedAt = now;
        this.deletedAt = null;
    }

    public void approve(String moderator, Instant now) {
        status = ReviewStatus.APPROVED;
        rejectionReason = null;
        moderatedBy = moderator;
        moderatedAt = now;
    }

    public void reject(String moderator, String reason, Instant now) {
        status = ReviewStatus.REJECTED;
        rejectionReason = Objects.requireNonNull(reason);
        moderatedBy = moderator;
        moderatedAt = now;
    }

    public void delete(Instant now) {
        deletedAt = now;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public boolean isPublic() {
        return status == ReviewStatus.APPROVED && deletedAt == null;
    }

    public record Content(int rating, String title, String body) {
    }
}
