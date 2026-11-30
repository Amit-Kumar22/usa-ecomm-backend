package com.biharibazaar.api.payment.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * A verified webhook, kept exactly as received. Its unique PayPal event id makes repeated deliveries
 * harmless.
 */
@Getter
@Entity
@Table(name = "payment_events")
public class PaymentEvent extends BaseEntity {

    public static final int MAX_ATTEMPTS = 12;
    private static final int MAX_ERROR_LENGTH = 500;
    private static final long MAX_DELAY_MINUTES = 60;

    @Column(name = "paypal_event_id", nullable = false, length = 64, updatable = false)
    private String paypalEventId;

    @Column(name = "event_type", nullable = false, length = 64, updatable = false)
    private String eventType;

    @Column(name = "resource_id", length = 64, updatable = false)
    private String resourceId;

    @Column(name = "payload", nullable = false, columnDefinition = "MEDIUMTEXT", updatable = false)
    private String payload;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "processing_error", length = MAX_ERROR_LENGTH)
    private String processingError;

    protected PaymentEvent() {
        // Required by JPA.
    }

    /**
     * @param firstRetryAt when the retry job may pick it up, leaving time for the immediate attempt
     */
    public PaymentEvent(String paypalEventId, String eventType, String resourceId, String payload, Instant receivedAt,
                        Instant firstRetryAt) {
        this.paypalEventId = Objects.requireNonNull(paypalEventId);
        this.eventType = Objects.requireNonNull(eventType);
        this.resourceId = resourceId;
        this.payload = Objects.requireNonNull(payload);
        this.receivedAt = Objects.requireNonNull(receivedAt);
        this.nextAttemptAt = firstRetryAt;
    }

    public void processed(Instant now) {
        this.attempts++;
        this.processedAt = now;
        this.nextAttemptAt = null;
        this.processingError = null;
    }

    /**
     * @return false when this was the last attempt
     */
    public boolean failed(String error, Instant now) {
        this.attempts++;
        this.processingError = error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH);
        boolean retry = attempts < MAX_ATTEMPTS;
        this.nextAttemptAt = retry ? now.plus(Duration.ofMinutes(Math.min(MAX_DELAY_MINUTES, 1L << (attempts - 1)))) : null;
        return retry;
    }
}
