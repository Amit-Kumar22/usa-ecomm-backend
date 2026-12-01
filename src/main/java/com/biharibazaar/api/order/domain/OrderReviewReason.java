package com.biharibazaar.api.order.domain;

/**
 * Why an admin must look at an order.
 */
public enum OrderReviewReason {
    AMOUNT_MISMATCH("PayPal captured a different amount or currency than the order total."),
    REFERENCE_MISMATCH("The PayPal capture belongs to a different order."),
    PAID_AFTER_EXPIRY("The payment arrived after the order had expired or been cancelled and its stock was released."),
    STOCK_NOT_HELD("The order was paid, but its stock hold was gone."),
    DUPLICATE_PAYMENT("The customer paid more than once. Refund the extra payment."),
    REFUNDED_IN_PAYPAL("The payment was refunded in PayPal before it was recorded here."),
    REFUND_FAILED("A refund failed. Refund the customer by hand."),
    CHARGEBACK("PayPal reversed the payment (chargeback or dispute).");

    private final String description;

    OrderReviewReason(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
