package com.biharibazaar.api.common.csv;

/**
 * Protection against CSV/formula injection: spreadsheet apps execute cells starting with
 * {@code = + - @}, tab or carriage return. A leading apostrophe makes them plain text.
 */
public final class CsvSafety {

    private static final String FORMULA_PREFIXES = "=+-@\t\r";

    private CsvSafety() {
    }

    public static String neutralize(String value) {
        if (value != null && !value.isEmpty() && FORMULA_PREFIXES.indexOf(value.charAt(0)) >= 0) {
            return "'" + value;
        }
        return value;
    }

    public static String restore(String value) {
        if (value != null && value.length() > 1 && value.charAt(0) == '\''
                && FORMULA_PREFIXES.indexOf(value.charAt(1)) >= 0) {
            return value.substring(1);
        }
        return value;
    }
}
