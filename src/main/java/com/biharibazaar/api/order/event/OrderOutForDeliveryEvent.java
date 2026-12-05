package com.biharibazaar.api.order.event;

import java.time.Instant;

/**
 * The courier reported a parcel out for delivery. Can happen again after a failed delivery attempt.
 */
public record OrderOutForDeliveryEvent(String orderId, String orderNumber, String shipmentId, Instant occurredAt) {
}
