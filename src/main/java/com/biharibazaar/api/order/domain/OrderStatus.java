package com.biharibazaar.api.order.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Where an order is. Allowed changes are defined only in {@link OrderStateMachine}.
 */
public enum OrderStatus {
    /** Created with stock on hold until the payment deadline. */
    PENDING_PAYMENT,
    /** PayPal is still reviewing the payment; the stock stays on hold. */
    PAYMENT_PENDING_REVIEW,
    /** Payment verified on the server; the stock is allocated. */
    PAID,
    /** Being picked in the warehouse. */
    PROCESSING,
    PACKED,
    /** Handed to the courier. */
    SHIPPED,
    IN_TRANSIT,
    CUSTOMS_CLEARANCE,
    OUT_FOR_DELIVERY,
    DELIVERED,
    DELIVERY_FAILED,
    RETURNED_TO_ORIGIN,
    /** Do not ship until an admin has looked at it. */
    ON_HOLD,
    CANCELLED,
    /** The whole payment was refunded. */
    REFUNDED,
    /** Not paid in time; the stock and coupon were given back. */
    EXPIRED;

    private static final Set<OrderStatus> HANDED_OVER = EnumSet.of(SHIPPED, IN_TRANSIT, CUSTOMS_CLEARANCE,
            OUT_FOR_DELIVERY, DELIVERED, DELIVERY_FAILED, RETURNED_TO_ORIGIN);

    /** True once the parcel has left the warehouse. */
    public boolean isHandedOver() {
        return HANDED_OVER.contains(this);
    }
}
