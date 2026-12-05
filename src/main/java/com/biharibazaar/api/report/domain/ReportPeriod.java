package com.biharibazaar.api.report.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Whole days {@code from} to {@code to}, both included, in {@code zone}.
 */
public record ReportPeriod(LocalDate from, LocalDate to, ZoneId zone) {

    public Instant start() {
        return from.atStartOfDay(zone).toInstant();
    }

    public Instant end() {
        return to.plusDays(1).atStartOfDay(zone).toInstant();
    }

    /**
     * The start as stored in DATETIME columns, which hold UTC.
     */
    public LocalDateTime startUtc() {
        return LocalDateTime.ofInstant(start(), ZoneOffset.UTC);
    }

    public LocalDateTime endUtc() {
        return LocalDateTime.ofInstant(end(), ZoneOffset.UTC);
    }

    public LocalDate localDate(Instant instant) {
        return instant.atZone(zone).toLocalDate();
    }
}
