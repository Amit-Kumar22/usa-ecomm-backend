package com.biharibazaar.api.report.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.report.domain.ExchangeRate;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExchangeRatesTest {

    private final ExchangeRates rates = new ExchangeRates(List.of(
            new ExchangeRate(new BigDecimal("83.50"), LocalDate.parse("2026-01-01"), null),
            new ExchangeRate(new BigDecimal("84.00"), LocalDate.parse("2026-02-01"), null)));

    @Test
    void theRateInForceIsTheLatestThatStartedOnOrBeforeTheDay() {
        assertThat(rates.on(LocalDate.parse("2026-01-31"))).isEqualByComparingTo("83.50");
        assertThat(rates.on(LocalDate.parse("2026-02-01"))).isEqualByComparingTo("84.00");
        assertThat(rates.on(LocalDate.parse("2027-06-01"))).isEqualByComparingTo("84.00");
    }

    @Test
    void paiseBecomeCentsRoundedHalfUp() {
        // 1000.00 INR / 84 = 11.9047 USD
        assertThat(rates.inrToUsdMinor(100_000, LocalDate.parse("2026-02-15"))).isEqualTo(1190);
        // 4.20 INR / 84 = 0.05 USD exactly
        assertThat(rates.inrToUsdMinor(420, LocalDate.parse("2026-02-15"))).isEqualTo(5);
        assertThat(rates.inrToUsdMinor(0, LocalDate.parse("2026-02-15"))).isZero();
    }

    @Test
    void aDayBeforeTheFirstRateIsAClearError() {
        assertThatThrownBy(() -> rates.on(LocalDate.parse("2025-12-31")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("2025-12-31");
    }
}
