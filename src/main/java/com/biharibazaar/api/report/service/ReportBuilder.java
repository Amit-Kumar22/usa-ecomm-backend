package com.biharibazaar.api.report.service;

import com.biharibazaar.api.report.domain.ColumnType;
import com.biharibazaar.api.report.domain.ReportPeriod;
import com.biharibazaar.api.report.domain.ReportType;
import com.biharibazaar.api.report.dto.ReportTable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Collects the columns and rows of one report. Totals are kept for the columns marked as summable.
 */
final class ReportBuilder {

    private final ReportType type;
    private final List<ReportTable.Column> columns = new ArrayList<>();
    private final Set<String> summed = new LinkedHashSet<>();
    private final List<Map<String, Object>> rows = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();

    ReportBuilder(ReportType type) {
        this.type = type;
    }

    ReportBuilder column(String key, String label, ColumnType columnType) {
        columns.add(new ReportTable.Column(key, label, columnType));
        return this;
    }

    /**
     * A numeric column whose values add up to a meaningful total.
     */
    ReportBuilder summed(String key, String label, ColumnType columnType) {
        summed.add(key);
        return column(key, label, columnType);
    }

    ReportBuilder note(String note) {
        notes.add(note);
        return this;
    }

    /**
     * @param values in column order
     */
    void row(Object... values) {
        if (values.length != columns.size()) {
            throw new IllegalArgumentException("Expected " + columns.size() + " values but got " + values.length);
        }
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i++) {
            row.put(columns.get(i).key(), values[i]);
        }
        rows.add(row);
    }

    int size() {
        return rows.size();
    }

    ReportTable build(ReportPeriod period, Instant generatedAt) {
        return new ReportTable(type.slug(), type.title(), type.usesPeriod() ? period.from() : null,
                type.usesPeriod() ? period.to() : null, period.zone().getId(), generatedAt, List.copyOf(columns),
                rows, totals(), List.copyOf(notes));
    }

    private Map<String, Object> totals() {
        if (summed.isEmpty()) {
            return null;
        }
        Map<String, Object> totals = new LinkedHashMap<>();
        for (ReportTable.Column column : columns) {
            if (!summed.contains(column.key())) {
                continue;
            }
            if (column.type() == ColumnType.INTEGER) {
                totals.put(column.key(), rows.stream().map(row -> row.get(column.key())).filter(Number.class::isInstance)
                        .mapToLong(value -> ((Number) value).longValue()).sum());
            } else {
                totals.put(column.key(), rows.stream().map(row -> row.get(column.key()))
                        .filter(BigDecimal.class::isInstance).map(BigDecimal.class::cast)
                        .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add));
            }
        }
        return totals;
    }

    static BigDecimal money(Long minor) {
        return minor == null ? null : BigDecimal.valueOf(minor, 2);
    }

    static BigDecimal percent(long part, long whole) {
        return whole == 0 ? null : BigDecimal.valueOf(part * 100L).divide(BigDecimal.valueOf(whole), 2,
                RoundingMode.HALF_UP);
    }
}
