package com.biharibazaar.api.subscription.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Entity
@Table(name = "subscription_boxes")
public class SubscriptionBox {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "public_id", nullable = false, updatable = false, length = 36)
    private String publicId;

    @Column(name = "subscription_id", nullable = false, updatable = false)
    private Long subscriptionId;

    @Column(name = "box_number", nullable = false, updatable = false)
    private int boxNumber;

    @Column(name = "due_on", nullable = false, updatable = false)
    private LocalDate dueOn;

    @Column(name = "coupon_id", updatable = false)
    private Long couponId;

    @Column(name = "items_added", nullable = false)
    private int itemsAdded;

    @Column(name = "items_missing", nullable = false)
    private int itemsMissing;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SubscriptionBox() {
    }

    public SubscriptionBox(Long subscriptionId, int boxNumber, LocalDate dueOn, Long couponId, Instant now) {
        this.publicId = UUID.randomUUID().toString();
        this.subscriptionId = subscriptionId;
        this.boxNumber = boxNumber;
        this.dueOn = dueOn;
        this.couponId = couponId;
        this.createdAt = now;
    }

    public void filled(int added, int missing) {
        this.itemsAdded = added;
        this.itemsMissing = missing;
    }
}
