package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.order.domain.OrderPaymentStatus;
import com.biharibazaar.api.order.domain.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "OrderSummary")
public record OrderSummaryResponse(
        String publicId,
        @Schema(example = "ORD-2026-000001") String orderNumber,
        OrderStatus status,
        OrderPaymentStatus paymentStatus,
        MoneyResponse total,
        @Schema(description = "Units in the order", example = "3") int itemCount,
        Instant createdAt
) {
}
