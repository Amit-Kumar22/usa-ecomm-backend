package com.biharibazaar.api.report.domain;

/**
 * Days are counted in the report time zone, ending today unless CUSTOM.
 */
public enum RangePreset {
    TODAY,
    LAST_7_DAYS,
    LAST_30_DAYS,
    THIS_MONTH,
    LAST_MONTH,
    CUSTOM
}
