package com.biharibazaar.api.common.money;

/**
 * Thrown when an operation combines {@link Money} values of different currencies. This always
 * indicates a programming error, so it is unchecked and surfaces as a 500.
 */
public class CurrencyMismatchException extends IllegalArgumentException {

    public CurrencyMismatchException(String left, String right) {
        super("Currency mismatch: " + left + " vs " + right);
    }
}
