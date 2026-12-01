package com.biharibazaar.api.order.event;

/**
 * A parcel was delivered. Published for replacement parcels too.
 */
public record OrderDeliveredEvent(String orderId, String orderNumber, String shipmentId) {
}
