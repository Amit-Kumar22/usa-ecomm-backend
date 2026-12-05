package com.biharibazaar.api.report.domain;

/**
 * How a report value is written. MONEY values are decimals in major units (12.50); PERCENT values are
 * percentages (23.5 means 23.5 %).
 */
public enum ColumnType {
    TEXT,
    INTEGER,
    DECIMAL,
    MONEY,
    PERCENT,
    DATE,
    DATETIME
}
