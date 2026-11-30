package com.biharibazaar.api.order.domain;

public enum OrderStatus {
    /** Created with stock on hold until the payment deadline. */
    PENDING_PAYMENT,
    /** Not paid in time; the stock and coupon were given back. */
    EXPIRED
}
