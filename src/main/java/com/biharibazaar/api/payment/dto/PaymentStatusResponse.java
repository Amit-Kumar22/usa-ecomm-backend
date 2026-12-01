package com.biharibazaar.api.payment.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.order.domain.OrderPaymentStatus;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.payment.domain.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "PaymentStatus", description = "The server's own record. Show success only when orderStatus is PAID.")
public record PaymentStatusResponse(
        String orderId,
        @Schema(example = "ORD-2026-000001") String orderNumber,
        @Schema(example = "PAID") OrderStatus orderStatus,
        @Schema(description = "How much was paid or refunded", example = "PAID") OrderPaymentStatus orderPaymentStatus,
        MoneyResponse total,
        @Schema(description = "True when a payment can be started or captured now") boolean payable,
        @Schema(description = "Payment deadline") Instant payableUntil,
        @Schema(description = "True while a capture is being confirmed. Ask again in a few seconds, and do not start another payment")
        boolean confirming,
        @Schema(description = "Null before the first payment") PaymentAttempt payment
) {

    @Schema(name = "PaymentAttempt")
    public record PaymentAttempt(String paypalOrderId, PaymentStatus status,
                                 @Schema(example = "INSTRUMENT_DECLINED") String failureReason) {
    }
}
