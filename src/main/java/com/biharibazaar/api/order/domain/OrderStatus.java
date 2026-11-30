package com.biharibazaar.api.order.domain;

public enum OrderStatus {
    /** Created with stock on hold until the payment deadline. */
    PENDING_PAYMENT,
    /** PayPal is still reviewing the payment; the stock stays on hold. */
    PAYMENT_PENDING_REVIEW,
    /** Payment verified on the server; the stock is allocated. */
    PAID,
    /** Money was taken, but something is wrong. Do not ship until an admin has looked at it. */
    ON_HOLD,
    PARTIALLY_REFUNDED,
    REFUNDED,
    /** Not paid in time; the stock and coupon were given back. */
    EXPIRED
}
