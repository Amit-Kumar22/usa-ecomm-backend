package com.biharibazaar.api.report.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Rupees per US dollar from {@code effectiveDate} until the next rate. For internal reports only.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "exchange_rates")
public class ExchangeRate extends BaseEntity {

    public static final String BASE = "USD";
    public static final String QUOTE = "INR";

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "base_currency", nullable = false, length = 3, updatable = false)
    private String baseCurrency = BASE;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "quote_currency", nullable = false, length = 3, updatable = false)
    private String quoteCurrency = QUOTE;

    @Column(name = "rate", nullable = false, precision = 18, scale = 6)
    private BigDecimal rate;

    @Column(name = "effective_date", nullable = false)
    private LocalDate effectiveDate;

    @Column(name = "note", length = 255)
    private String note;

    protected ExchangeRate() {
        // Required by JPA.
    }

    public ExchangeRate(BigDecimal rate, LocalDate effectiveDate, String note) {
        update(rate, effectiveDate, note);
    }

    public void update(BigDecimal newRate, LocalDate newEffectiveDate, String newNote) {
        if (newRate.signum() <= 0) {
            throw new IllegalArgumentException("Rate must be positive");
        }
        this.rate = newRate;
        this.effectiveDate = Objects.requireNonNull(newEffectiveDate);
        this.note = newNote;
    }
}
