package com.biharibazaar.api.order.event;

/**
 * @param refundStarted true when a paid order's refund has been requested
 */
public record OrderCancelledEvent(String orderId, String orderNumber, boolean refundStarted) {
}
