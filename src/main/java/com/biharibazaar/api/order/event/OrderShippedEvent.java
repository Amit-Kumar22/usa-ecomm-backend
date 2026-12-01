package com.biharibazaar.api.order.event;

/**
 * A parcel was handed to the courier. Published for replacement parcels too.
 */
public record OrderShippedEvent(String orderId, String orderNumber, String shipmentId) {
}
