package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.order.domain.OrderActor;
import com.biharibazaar.api.order.domain.OrderReviewReason;
import com.biharibazaar.api.order.domain.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "AdminOrder")
public record AdminOrderResponse(
        OrderResponse order,
        String customerId,
        String customerName,
        String customerEmail,
        @Schema(description = "For an order on hold: where it continues. Null when a payment problem caused the hold")
        OrderStatus heldFrom,
        OrderReviewReason reviewReason,
        Instant reviewFlaggedAt,
        Instant paidAt,
        Instant shippedAt,
        Instant deliveredAt,
        Instant cancelledAt,
        String cancelReason,
        @Schema(description = "Every status change, oldest first") List<HistoryEntry> history,
        @Schema(description = "Internal; never shown to customers") List<Note> notes,
        List<OrderShipmentResponse> shipments
) {

    @Schema(name = "OrderHistoryEntry")
    public record HistoryEntry(
            @Schema(description = "Null for the first entry") OrderStatus from,
            OrderStatus to,
            OrderActor.Type actor,
            @Schema(description = "User publicId; null for SYSTEM and PAYMENT") String actorId,
            String note,
            @Schema(description = "Forced by a SUPER_ADMIN") boolean override,
            Instant at
    ) {
    }

    @Schema(name = "OrderNote")
    public record Note(String publicId, String note, String authorId, Instant createdAt) {
    }
}
