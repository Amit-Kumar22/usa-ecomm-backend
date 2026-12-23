package com.biharibazaar.api.question.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.util.Objects;

/**
 * A shopper's question about a product. It becomes public once the store answers it.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "product_questions")
public class ProductQuestion extends BaseEntity {

    @Column(name = "product_id", nullable = false, updatable = false)
    private Long productId;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "question", nullable = false, length = 500)
    private String question;

    @Column(name = "author_name", nullable = false, length = 80)
    private String authorName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private QuestionStatus status;

    @Column(name = "answer", length = 2000)
    private String answer;

    @Column(name = "answered_by", length = 64)
    private String answeredBy;

    @Column(name = "answered_at")
    private Instant answeredAt;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected ProductQuestion() {
    }

    public ProductQuestion(Long productId, Long userId, String question, String authorName) {
        this.productId = Objects.requireNonNull(productId);
        this.userId = Objects.requireNonNull(userId);
        this.question = Objects.requireNonNull(question);
        this.authorName = Objects.requireNonNull(authorName);
        this.status = QuestionStatus.PENDING;
    }

    /**
     * Answers or edits the answer. Returns true when the asker has not been told yet.
     */
    public boolean answer(String answer, String staffId, Instant now) {
        boolean first = status != QuestionStatus.ANSWERED;
        this.answer = Objects.requireNonNull(answer);
        this.answeredBy = staffId;
        this.answeredAt = now;
        this.rejectionReason = null;
        this.status = QuestionStatus.ANSWERED;
        return first;
    }

    public void reject(String reason, String staffId, Instant now) {
        this.rejectionReason = Objects.requireNonNull(reason);
        this.answeredBy = staffId;
        this.answeredAt = now;
        this.status = QuestionStatus.REJECTED;
    }

    public void delete(Instant now) {
        this.deletedAt = now;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }
}
