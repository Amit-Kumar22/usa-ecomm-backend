package com.biharibazaar.api.report.service;

import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.report.config.ReportProperties;
import com.biharibazaar.api.report.domain.RangePreset;
import com.biharibazaar.api.report.domain.ReportPeriod;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Component
@RequiredArgsConstructor
public class ReportPeriods {

    private final ReportProperties properties;
    private final Clock clock;

    /**
     * @param from required with CUSTOM, ignored otherwise
     * @param to   required with CUSTOM, ignored otherwise
     */
    public ReportPeriod resolve(RangePreset preset, LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(clock.withZone(properties.timeZone()));
        return switch (preset) {
            case TODAY -> period(today, today);
            case LAST_7_DAYS -> period(today.minusDays(6), today);
            case LAST_30_DAYS -> period(today.minusDays(29), today);
            case THIS_MONTH -> period(today.withDayOfMonth(1), today);
            case LAST_MONTH -> {
                LocalDate first = today.withDayOfMonth(1).minusMonths(1);
                yield period(first, first.withDayOfMonth(first.lengthOfMonth()));
            }
            case CUSTOM -> custom(from, to, today);
        };
    }

    private ReportPeriod custom(LocalDate from, LocalDate to, LocalDate today) {
        if (from == null) {
            throw ValidationException.ofField("from", "is required with range=CUSTOM", "NotNull");
        }
        if (to == null) {
            throw ValidationException.ofField("to", "is required with range=CUSTOM", "NotNull");
        }
        if (to.isBefore(from)) {
            throw ValidationException.ofField("to", "must not be before from", "Range");
        }
        if (from.isAfter(today)) {
            throw ValidationException.ofField("from", "must not be in the future", "Range");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > properties.maxRangeDays()) {
            throw ValidationException.ofField("to", "the range may be at most " + properties.maxRangeDays() + " days",
                    "Range");
        }
        return period(from, to);
    }

    private ReportPeriod period(LocalDate from, LocalDate to) {
        return new ReportPeriod(from, to, properties.timeZone());
    }
}
