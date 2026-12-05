package com.biharibazaar.api.settings.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Duration;
import java.util.Objects;

/**
 * There is at most one row.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "store_settings")
public class StoreSettings extends BaseEntity {

    @Column(name = "singleton", nullable = false, updatable = false)
    private int singleton = 1;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "min_order_value_minor", nullable = false)
    private long minOrderValueMinor;

    @Column(name = "free_shipping_threshold_minor")
    private Long freeShippingThresholdMinor;

    @Column(name = "reservation_ttl_minutes", nullable = false)
    private int reservationTtlMinutes;

    @Column(name = "support_email", nullable = false, length = 254)
    private String supportEmail;

    @Column(name = "support_whatsapp", length = 16)
    private String supportWhatsapp;

    public StoreSettings() {
        // Required by JPA; filled by update().
    }

    public void update(Money minOrderValue, Money freeShippingThreshold, Duration reservationTtl, String newSupportEmail,
                       String newSupportWhatsapp) {
        this.currency = minOrderValue.currency();
        this.minOrderValueMinor = minOrderValue.amountMinor();
        this.freeShippingThresholdMinor = freeShippingThreshold == null ? null : freeShippingThreshold.amountMinor();
        this.reservationTtlMinutes = Math.toIntExact(reservationTtl.toMinutes());
        this.supportEmail = Objects.requireNonNull(newSupportEmail);
        this.supportWhatsapp = newSupportWhatsapp;
    }

    public Money minOrderValue() {
        return Money.ofMinor(minOrderValueMinor, currency);
    }

    public Money freeShippingThreshold() {
        return freeShippingThresholdMinor == null ? null : Money.ofMinor(freeShippingThresholdMinor, currency);
    }

    public Duration reservationTtl() {
        return Duration.ofMinutes(reservationTtlMinutes);
    }
}
