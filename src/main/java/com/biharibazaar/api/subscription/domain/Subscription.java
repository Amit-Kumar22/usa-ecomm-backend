package com.biharibazaar.api.subscription.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.time.LocalDate;

@Getter
@Entity
@Table(name = "subscriptions")
public class Subscription extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "plan_id", nullable = false, updatable = false)
    private Long planId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private SubscriptionStatus status;

    @Column(name = "next_box_on", nullable = false)
    private LocalDate nextBoxOn;

    @Column(name = "boxes", nullable = false)
    private int boxes;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    protected Subscription() {
    }

    public Subscription(Long userId, Long planId, LocalDate firstBoxOn) {
        this.userId = userId;
        this.planId = planId;
        this.nextBoxOn = firstBoxOn;
        this.status = SubscriptionStatus.ACTIVE;
    }

    /** @return the new box's number */
    public int boxCreated(int intervalDays) {
        boxes++;
        nextBoxOn = nextBoxOn.plusDays(intervalDays);
        return boxes;
    }

    public void skip(int intervalDays) {
        requireNotCancelled();
        nextBoxOn = nextBoxOn.plusDays(intervalDays);
    }

    public void pause() {
        requireNotCancelled();
        status = SubscriptionStatus.PAUSED;
    }

    public void resume(LocalDate today) {
        requireNotCancelled();
        status = SubscriptionStatus.ACTIVE;
        if (nextBoxOn.isBefore(today)) {
            nextBoxOn = today;
        }
    }

    public void cancel(Instant now) {
        requireNotCancelled();
        status = SubscriptionStatus.CANCELLED;
        cancelledAt = now;
    }

    private void requireNotCancelled() {
        if (status == SubscriptionStatus.CANCELLED) {
            throw new ConflictException(ErrorCode.CONFLICT, "This subscription is cancelled.");
        }
    }
}
