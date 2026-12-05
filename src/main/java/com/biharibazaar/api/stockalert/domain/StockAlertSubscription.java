package com.biharibazaar.api.stockalert.domain;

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
 * One customer waiting for one variant. The row is reused when they subscribe again.
 */
@Getter
@Entity
@Table(name = "stock_alert_subscriptions")
public class StockAlertSubscription extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private Long variantId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 16)
    private StockAlertStatus status;

    @Column(name = "notified_at")
    private Instant notifiedAt;

    protected StockAlertSubscription() {
        // Required by JPA.
    }

    public StockAlertSubscription(Long userId, Long variantId) {
        this.userId = Objects.requireNonNull(userId);
        this.variantId = Objects.requireNonNull(variantId);
        this.status = StockAlertStatus.ACTIVE;
    }

    public void activate() {
        status = StockAlertStatus.ACTIVE;
        notifiedAt = null;
    }

    public void cancel() {
        status = StockAlertStatus.CANCELLED;
    }

    public void notified(Instant now) {
        status = StockAlertStatus.NOTIFIED;
        notifiedAt = now;
    }
}
