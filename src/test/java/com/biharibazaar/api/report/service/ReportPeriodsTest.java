package com.biharibazaar.api.report.service;

import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.report.config.ReportProperties;
import com.biharibazaar.api.report.domain.RangePreset;
import com.biharibazaar.api.report.domain.ReportPeriod;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReportPeriodsTest {

    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    // 03:00 UTC on 1 March is still 28 February in New York.
    private final ReportPeriods periods = new ReportPeriods(
            new ReportProperties(NEW_YORK, Duration.ofSeconds(60), 10, 31, 1000),
            Clock.fixed(Instant.parse("2026-03-01T03:00:00Z"), ZoneOffset.UTC));

    @Test
    void presetsCountWholeDaysInTheReportTimeZone() {
        ReportPeriod today = periods.resolve(RangePreset.TODAY, null, null);
        assertThat(today.from()).isEqualTo(LocalDate.parse("2026-02-28"));
        assertThat(today.start()).isEqualTo(Instant.parse("2026-02-28T05:00:00Z"));
        assertThat(today.end()).isEqualTo(Instant.parse("2026-03-01T05:00:00Z"));
        assertThat(periods.resolve(RangePreset.LAST_7_DAYS, null, null).from()).isEqualTo(LocalDate.parse("2026-02-22"));
        assertThat(periods.resolve(RangePreset.LAST_30_DAYS, null, null).from()).isEqualTo(LocalDate.parse("2026-01-30"));
        assertThat(periods.resolve(RangePreset.THIS_MONTH, null, null).from()).isEqualTo(LocalDate.parse("2026-02-01"));
        ReportPeriod lastMonth = periods.resolve(RangePreset.LAST_MONTH, null, null);
        assertThat(lastMonth.from()).isEqualTo(LocalDate.parse("2026-01-01"));
        assertThat(lastMonth.to()).isEqualTo(LocalDate.parse("2026-01-31"));
    }

    @Test
    void customRangesAreChecked() {
        assertThat(periods.resolve(RangePreset.CUSTOM, LocalDate.parse("2026-02-01"), LocalDate.parse("2026-02-10")).to())
                .isEqualTo(LocalDate.parse("2026-02-10"));
        assertThatThrownBy(() -> periods.resolve(RangePreset.CUSTOM, null, LocalDate.parse("2026-02-10")))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> periods.resolve(RangePreset.CUSTOM, LocalDate.parse("2026-02-10"),
                LocalDate.parse("2026-02-01"))).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> periods.resolve(RangePreset.CUSTOM, LocalDate.parse("2026-03-02"),
                LocalDate.parse("2026-03-03"))).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> periods.resolve(RangePreset.CUSTOM, LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-02-01"))).isInstanceOf(ValidationException.class);
    }
}
