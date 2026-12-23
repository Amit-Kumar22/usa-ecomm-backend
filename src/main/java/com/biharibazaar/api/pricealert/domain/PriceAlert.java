package com.biharibazaar.api.pricealert.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.util.Objects;

@Getter
@Entity
@Table(name = "price_alerts")
public class PriceAlert extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private Long variantId;

    @Column(name = "reference_price_minor", nullable = false)
    private long referencePriceMinor;

    @Column(name = "target_price_minor")
    private Long targetPriceMinor;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private PriceAlertStatus status;

    @Column(name = "notified_at")
    private Instant notifiedAt;

    @Column(name = "notified_price_minor")
    private Long notifiedPriceMinor;

    protected PriceAlert() {
    }

    public PriceAlert(Long userId, Long variantId, long referencePriceMinor, Long targetPriceMinor) {
        this.userId = Objects.requireNonNull(userId);
        this.variantId = Objects.requireNonNull(variantId);
        watch(referencePriceMinor, targetPriceMinor);
    }

    /** (Re)starts watching from the current price. */
    public void watch(long referencePriceMinor, Long targetPriceMinor) {
        this.referencePriceMinor = referencePriceMinor;
        this.targetPriceMinor = targetPriceMinor;
        this.status = PriceAlertStatus.ACTIVE;
        this.notifiedAt = null;
        this.notifiedPriceMinor = null;
    }

    /** True when {@code currentPriceMinor} is low enough to tell the customer. */
    public boolean isMetBy(long currentPriceMinor) {
        return targetPriceMinor == null ? currentPriceMinor < referencePriceMinor : currentPriceMinor <= targetPriceMinor;
    }

    public void markNotified(long priceMinor, Instant now) {
        this.status = PriceAlertStatus.NOTIFIED;
        this.notifiedAt = now;
        this.notifiedPriceMinor = priceMinor;
    }

    public void cancel() {
        this.status = PriceAlertStatus.CANCELLED;
    }
}
