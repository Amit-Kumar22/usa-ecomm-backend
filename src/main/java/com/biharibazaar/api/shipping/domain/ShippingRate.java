package com.biharibazaar.api.shipping.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Objects;

/**
 * The price for chargeable weights up to and including {@code upToWeightG} that no smaller slab covers.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "shipping_rates")
public class ShippingRate extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "zone_id", nullable = false, updatable = false)
    private ShippingZone zone;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "service_level", nullable = false, length = 16, updatable = false)
    private ServiceLevel serviceLevel;

    @Column(name = "up_to_weight_g", nullable = false, updatable = false)
    private int upToWeightG;

    @Embedded
    @AttributeOverride(name = "amountMinor", column = @Column(name = "price_amount_minor", nullable = false))
    @AttributeOverride(name = "currency", column = @Column(name = "price_currency", nullable = false, length = 3))
    private Money price;

    protected ShippingRate() {
        // Required by JPA.
    }

    public ShippingRate(ShippingZone zone, ServiceLevel serviceLevel, int upToWeightG, Money price) {
        this.zone = Objects.requireNonNull(zone);
        this.serviceLevel = Objects.requireNonNull(serviceLevel);
        this.upToWeightG = upToWeightG;
        this.price = Objects.requireNonNull(price);
    }
}
