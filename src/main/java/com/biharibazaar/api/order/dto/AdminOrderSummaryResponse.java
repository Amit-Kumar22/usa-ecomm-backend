package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.order.domain.OrderPaymentStatus;
import com.biharibazaar.api.order.domain.OrderReviewReason;
import com.biharibazaar.api.order.domain.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "AdminOrderSummary")
public record AdminOrderSummaryResponse(
        String publicId,
        String orderNumber,
        OrderStatus status,
        OrderPaymentStatus paymentStatus,
        @Schema(description = "Set when the order was flagged for an admin to check") OrderReviewReason reviewReason,
        String customerId,
        String customerName,
        String customerEmail,
        @Schema(example = "NJ") String shipToState,
        MoneyResponse total,
        Instant createdAt
) {
}
