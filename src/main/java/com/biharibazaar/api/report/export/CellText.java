package com.biharibazaar.api.report.export;

import com.biharibazaar.api.report.domain.ColumnType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Report values as text, for CSV and headers.
 */
final class CellText {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private CellText() {
    }

    static String of(Object value, ColumnType type, ZoneId zone) {
        return switch (value) {
            case null -> "";
            case BigDecimal decimal -> decimal.toPlainString();
            case Instant instant -> DATE_TIME.format(instant.atZone(zone));
            default -> type == ColumnType.TEXT ? safe(value.toString()) : value.toString();
        };
    }

    /**
     * Spreadsheets run text starting with these characters as a formula; a leading quote keeps it text.
     */
    static String safe(String text) {
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            return "'" + text;
        }
        return text;
    }
}
