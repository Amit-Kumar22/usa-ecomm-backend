package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.order.domain.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "OrderDetail")
public record OrderDetailResponse(
        OrderResponse order,
        @Schema(description = "Status changes, oldest first") List<TimelineEntry> timeline,
        @Schema(description = "Parcels that have been sent, oldest first") List<OrderShipmentResponse> shipments,
        @Schema(description = "True when POST /orders/{orderId}/cancel is possible") boolean cancellable,
        @Schema(description = "Problems can be reported until this time; null when they cannot") Instant reportIssuesUntil,
        @Schema(description = "True when the invoice can be downloaded") boolean invoiceAvailable
) {

    @Schema(name = "OrderTimelineEntry")
    public record TimelineEntry(OrderStatus status, Instant at) {
    }
}
