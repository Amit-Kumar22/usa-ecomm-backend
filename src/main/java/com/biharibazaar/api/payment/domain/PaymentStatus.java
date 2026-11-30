package com.biharibazaar.api.payment.domain;

public enum PaymentStatus {
    /** Waiting for the customer to approve it in PayPal. */
    CREATED,
    APPROVED,
    CAPTURED,
    /** PayPal is reviewing the capture. */
    PENDING,
    FAILED,
    /** Cancelled by the customer, replaced by a newer attempt, or too late. */
    CANCELLED,
    REFUNDED,
    PARTIALLY_REFUNDED;

    /**
     * True while the payment can still be captured.
     */
    public boolean isOpen() {
        return this == CREATED || this == APPROVED;
    }
}
