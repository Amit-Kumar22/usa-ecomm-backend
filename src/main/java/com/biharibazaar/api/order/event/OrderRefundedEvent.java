package com.biharibazaar.api.order.event;

/**
 * PayPal completed a refund.
 */
public record OrderRefundedEvent(String orderId, String orderNumber, String refundId, long amountMinor, String currency) {
}
