package com.biharibazaar.api.order.domain;

/**
 * Published inside the transaction that changes an order's status, so other modules can keep their own
 * records in step. Use the outbox for emails and other side effects.
 */
public record OrderStatusChanged(CustomerOrder order, OrderStatus from, OrderStatus to) {
}
