package com.biharibazaar.api.order.domain;

/**
 * How much of the order's money we hold. Kept apart from {@link OrderStatus}, which says where the
 * order is.
 */
public enum OrderPaymentStatus {
    UNPAID,
    /** PayPal is reviewing the payment. */
    PENDING,
    PAID,
    PARTIALLY_REFUNDED,
    REFUNDED;

    /** True once money was taken, also after refunds. */
    public boolean isCaptured() {
        return this == PAID || this == PARTIALLY_REFUNDED || this == REFUNDED;
    }
}
