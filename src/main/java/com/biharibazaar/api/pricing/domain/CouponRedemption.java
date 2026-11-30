package com.biharibazaar.api.pricing.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.util.Objects;

/**
 * One use of a coupon by an order. It counts towards the limits from order creation, and stops
 * counting if the unpaid order expires.
 */
@Getter
@Entity
@Table(name = "coupon_redemptions")
public class CouponRedemption extends BaseEntity {

    @Column(name = "coupon_id", nullable = false, updatable = false)
    private Long couponId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "order_id", nullable = false, updatable = false)
    private Long orderId;

    @Column(name = "discount_minor", nullable = false, updatable = false)
    private long discountMinor;

    @Column(name = "released_at")
    private Instant releasedAt;

    protected CouponRedemption() {
        // Required by JPA.
    }

    public CouponRedemption(Long couponId, Long userId, Long orderId, long discountMinor) {
        this.couponId = Objects.requireNonNull(couponId);
        this.userId = Objects.requireNonNull(userId);
        this.orderId = Objects.requireNonNull(orderId);
        this.discountMinor = discountMinor;
    }

    public void release(Instant now) {
        if (releasedAt == null) {
            releasedAt = now;
        }
    }
}
