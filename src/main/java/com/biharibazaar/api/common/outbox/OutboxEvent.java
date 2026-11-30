package com.biharibazaar.api.common.outbox;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.util.Objects;

@Getter
@Entity
@Table(name = "outbox_events")
public class OutboxEvent extends BaseEntity {

    private static final int MAX_ERROR_LENGTH = 500;
    private static final long MAX_DELAY_SECONDS = 3600;

    @Column(name = "event_type", nullable = false, length = 64, updatable = false)
    private String eventType;

    @Column(name = "aggregate_id", nullable = false, length = 64, updatable = false)
    private String aggregateId;

    @Column(name = "payload", nullable = false, columnDefinition = "TEXT", updatable = false)
    private String payload;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "last_error", length = MAX_ERROR_LENGTH)
    private String lastError;

    protected OutboxEvent() {
        // Required by JPA.
    }

    OutboxEvent(String eventType, String aggregateId, String payload, Instant now) {
        this.eventType = Objects.requireNonNull(eventType);
        this.aggregateId = Objects.requireNonNull(aggregateId);
        this.payload = Objects.requireNonNull(payload);
        this.nextAttemptAt = now;
    }

    void published(Instant now) {
        this.attempts++;
        this.publishedAt = now;
        this.nextAttemptAt = null;
        this.lastError = null;
    }

    void failed(String error, Instant now) {
        this.attempts++;
        this.lastError = error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH);
        this.nextAttemptAt = now.plusSeconds(Math.min(MAX_DELAY_SECONDS, 10L << Math.min(attempts, 10)));
    }
}
