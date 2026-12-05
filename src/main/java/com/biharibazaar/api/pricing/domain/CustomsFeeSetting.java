package com.biharibazaar.api.pricing.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;

import java.util.Objects;

/**
 * The fixed customs processing and brokerage fee per order. There is at most one row, and none until an
 * admin sets the fee.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "customs_fee_settings")
public class CustomsFeeSetting extends BaseEntity {

    @Column(name = "singleton", nullable = false, updatable = false)
    private int singleton = 1;

    @Embedded
    @AttributeOverride(name = "amountMinor", column = @Column(name = "fee_amount_minor", nullable = false))
    @AttributeOverride(name = "currency", column = @Column(name = "fee_currency", nullable = false, length = 3))
    private Money fee;

    protected CustomsFeeSetting() {
        // Required by JPA.
    }

    public CustomsFeeSetting(Money fee) {
        change(fee);
    }

    public void change(Money newFee) {
        this.fee = Objects.requireNonNull(newFee);
    }
}
