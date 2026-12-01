package com.biharibazaar.api.shipping.domain;

import com.biharibazaar.api.order.domain.OrderStateMachine;
import com.biharibazaar.api.order.domain.OrderStatus;

public enum ShipmentStatus {
    /** Waiting to be picked. */
    READY,
    PICKING,
    PACKED,
    /** Has a tracking number; waiting for the courier. */
    BOOKED,
    SHIPPED(OrderStatus.SHIPPED),
    IN_TRANSIT(OrderStatus.IN_TRANSIT),
    CUSTOMS_CLEARANCE(OrderStatus.CUSTOMS_CLEARANCE),
    OUT_FOR_DELIVERY(OrderStatus.OUT_FOR_DELIVERY),
    DELIVERED(OrderStatus.DELIVERED),
    DELIVERY_FAILED(OrderStatus.DELIVERY_FAILED),
    RETURNED_TO_ORIGIN(OrderStatus.RETURNED_TO_ORIGIN),
    CANCELLED;

    private final OrderStatus orderStatus;

    ShipmentStatus() {
        this(null);
    }

    ShipmentStatus(OrderStatus orderStatus) {
        this.orderStatus = orderStatus;
    }

    /** Still in the warehouse. */
    public boolean isOpen() {
        return this == READY || this == PICKING || this == PACKED || this == BOOKED;
    }

    /** True once the courier has the parcel. */
    public boolean isHandedOver() {
        return orderStatus != null;
    }

    /**
     * The order status this tracking status stands for, or null before the parcel is handed over.
     */
    public OrderStatus orderStatus() {
        return orderStatus;
    }

    /**
     * Tracking follows the same rules as orders.
     */
    public boolean canMoveTo(ShipmentStatus next) {
        return isHandedOver() && next.isHandedOver() && OrderStateMachine.allowedFrom(orderStatus).contains(next.orderStatus);
    }
}
