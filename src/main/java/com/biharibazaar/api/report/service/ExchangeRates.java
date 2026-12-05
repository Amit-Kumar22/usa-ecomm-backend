package com.biharibazaar.api.report.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.report.domain.ExchangeRate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * The rates in force by date, loaded once per report.
 */
public final class ExchangeRates {

    private final NavigableMap<LocalDate, BigDecimal> byDate = new TreeMap<>();

    public ExchangeRates(List<ExchangeRate> rates) {
        rates.forEach(rate -> byDate.put(rate.getEffectiveDate(), rate.getRate()));
    }

    /**
     * Rupees per dollar on the day.
     *
     * @throws BusinessRuleException EXCHANGE_RATE_MISSING when no rate starts on or before the day
     */
    public BigDecimal on(LocalDate day) {
        Map.Entry<LocalDate, BigDecimal> entry = byDate.floorEntry(day);
        if (entry == null) {
            throw new BusinessRuleException(ErrorCode.EXCHANGE_RATE_MISSING,
                    "Add a USD/INR exchange rate effective on or before " + day + " first.");
        }
        return entry.getValue();
    }

    /**
     * Converts paise to US cents at the day's rate, rounding half up.
     */
    public long inrToUsdMinor(long paise, LocalDate day) {
        return BigDecimal.valueOf(paise).divide(on(day), 0, RoundingMode.HALF_UP).longValueExact();
    }
}
