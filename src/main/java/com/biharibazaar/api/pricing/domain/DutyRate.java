package com.biharibazaar.api.pricing.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * The total US import duty for goods of Indian origin under an HS code prefix, including any
 * additional tariffs.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "duty_rates")
public class DutyRate extends BaseEntity {

    @Column(name = "hs_code", nullable = false, length = 10)
    private String hsCode;

    @Column(name = "rate_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal ratePercent;

    @Column(name = "description", length = 255)
    private String description;

    protected DutyRate() {
        // Required by JPA.
    }

    public DutyRate(String hsCode, BigDecimal ratePercent, String description) {
        update(hsCode, ratePercent, description);
    }

    public void update(String newHsCode, BigDecimal newRatePercent, String newDescription) {
        this.hsCode = Objects.requireNonNull(newHsCode);
        this.ratePercent = Objects.requireNonNull(newRatePercent);
        this.description = newDescription;
    }
}
