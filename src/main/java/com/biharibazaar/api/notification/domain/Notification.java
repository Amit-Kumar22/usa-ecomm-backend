package com.biharibazaar.api.notification.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * One message on one channel. Moves PENDING → SENDING → SENT, back to PENDING after a temporary failure,
 * or to FAILED/SKIPPED. Its content is encrypted and removed once it is no longer needed.
 */
@Getter
@Entity
@Table(name = "notifications")
public class Notification extends BaseEntity {

    private static final int MAX_ERROR_LENGTH = 500;

    @Column(name = "user_id", updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "channel", nullable = false, length = 8, updatable = false)
    private NotificationChannel channel;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "template", nullable = false, length = 40, updatable = false)
    private NotificationTemplate template;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "category", nullable = false, length = 16, updatable = false)
    private NotificationCategory category;

    @Column(name = "recipient", length = 254, updatable = false)
    private String recipient;

    @Column(name = "subject", length = 255, updatable = false)
    private String subject;

    @Column(name = "content", columnDefinition = "MEDIUMTEXT")
    private String content;

    @Column(name = "dedup_key", length = 191, updatable = false)
    private String dedupKey;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 16)
    private NotificationStatus status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "last_error", length = MAX_ERROR_LENGTH)
    private String lastError;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected Notification() {
        // Required by JPA.
    }

    /**
     * @param encryptedContent already encrypted; never plain text
     */
    public Notification(Long userId, NotificationChannel channel, NotificationTemplate template, String recipient,
                        String subject, String encryptedContent, String dedupKey, Instant now) {
        this.userId = userId;
        this.channel = Objects.requireNonNull(channel);
        this.template = Objects.requireNonNull(template);
        this.category = template.getCategory();
        this.recipient = recipient;
        this.subject = subject == null || subject.length() <= 255 ? subject : subject.substring(0, 255);
        this.content = Objects.requireNonNull(encryptedContent);
        this.dedupKey = dedupKey;
        this.status = NotificationStatus.PENDING;
        this.nextAttemptAt = now;
    }

    /**
     * True when a sender may claim it: a pending row that is due, or a claim that has expired.
     */
    public boolean isDue(Instant now) {
        return (status == NotificationStatus.PENDING || status == NotificationStatus.SENDING)
                && nextAttemptAt != null && !nextAttemptAt.isAfter(now);
    }

    public void claim(Instant now, Duration lease) {
        status = NotificationStatus.SENDING;
        attempts++;
        nextAttemptAt = now.plus(lease);
    }

    public void sent(Instant now) {
        status = NotificationStatus.SENT;
        sentAt = now;
        nextAttemptAt = null;
        lastError = null;
        content = null;
    }

    public void skipped(String reason) {
        status = NotificationStatus.SKIPPED;
        nextAttemptAt = null;
        lastError = truncate(reason);
        content = null;
    }

    /**
     * @param retryAt when to try again, or null to give up
     */
    public void failed(String error, Instant retryAt) {
        lastError = truncate(error);
        if (retryAt == null) {
            status = NotificationStatus.FAILED;
            nextAttemptAt = null;
        } else {
            status = NotificationStatus.PENDING;
            nextAttemptAt = retryAt;
        }
    }

    public boolean isRetryable() {
        return status == NotificationStatus.FAILED && content != null;
    }

    /**
     * Starts again with a fresh set of attempts, e.g. after the mail server was fixed.
     */
    public void retry(Instant now) {
        if (!isRetryable()) {
            throw new IllegalStateException("Notification " + getPublicId() + " cannot be retried");
        }
        status = NotificationStatus.PENDING;
        attempts = 0;
        nextAttemptAt = now;
    }

    private static String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= MAX_ERROR_LENGTH ? text : text.substring(0, MAX_ERROR_LENGTH);
    }
}
