package com.biharibazaar.api.order.event;

/**
 * PayPal declined a payment attempt. The order may still be payable with another attempt.
 */
public record PaymentFailedEvent(String orderId, String orderNumber, String paymentId, String reason) {
}
