package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.shipping.domain.ShipmentKind;
import com.biharibazaar.api.shipping.domain.ShipmentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "OrderShipment")
public record OrderShipmentResponse(
        String shipmentId,
        @Schema(description = "RESHIP replaces damaged, wrong or missing items") ShipmentKind kind,
        @Schema(example = "IN_TRANSIT") ShipmentStatus status,
        @Schema(example = "DHL Express") String carrier,
        String trackingNumber,
        @Schema(description = "Open it to track the parcel; null when the courier has no link") String trackingUrl,
        Instant shippedAt,
        Instant deliveredAt,
        @Schema(description = "Oldest first") List<Event> events
) {

    @Schema(name = "OrderShipmentEvent")
    public record Event(ShipmentStatus status, String description, String location, Instant occurredAt) {
    }
}
