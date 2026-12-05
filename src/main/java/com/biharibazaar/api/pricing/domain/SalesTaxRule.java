package com.biharibazaar.api.pricing.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Sales tax for one state. No tax is charged without an enabled rule; enable a rule only where the
 * business is registered to collect sales tax.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "sales_tax_rules")
public class SalesTaxRule extends BaseEntity {

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "state_code", nullable = false, length = 2, updatable = false)
    private String stateCode;

    @Column(name = "rate_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal ratePercent;

    @Column(name = "shipping_taxable", nullable = false)
    private boolean shippingTaxable;

    @Column(name = "duties_taxable", nullable = false)
    private boolean dutiesTaxable;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    protected SalesTaxRule() {
        // Required by JPA.
    }

    public SalesTaxRule(String stateCode) {
        this.stateCode = Objects.requireNonNull(stateCode);
    }

    public void update(BigDecimal newRatePercent, boolean newShippingTaxable, boolean newDutiesTaxable, boolean newEnabled) {
        this.ratePercent = Objects.requireNonNull(newRatePercent);
        this.shippingTaxable = newShippingTaxable;
        this.dutiesTaxable = newDutiesTaxable;
        this.enabled = newEnabled;
    }
}
