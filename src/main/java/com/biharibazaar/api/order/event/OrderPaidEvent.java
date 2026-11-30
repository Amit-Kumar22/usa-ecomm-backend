package com.biharibazaar.api.order.event;

import java.time.Instant;

/**
 * The payment was verified and the order's stock is allocated.
 */
public record OrderPaidEvent(String orderId, String orderNumber, String paymentId, long amountMinor, String currency,
                             Instant paidAt) {
}
