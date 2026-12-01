package com.biharibazaar.api.payment.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.order.domain.OrderReviewReason;
import com.biharibazaar.api.order.domain.OrderPaymentStatus;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.payment.domain.PaymentPlatform;
import com.biharibazaar.api.payment.domain.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "AdminPayment")
public record AdminPaymentResponse(
        String publicId,
        String orderId,
        String orderNumber,
        OrderStatus orderStatus,
        OrderPaymentStatus orderPaymentStatus,
        @Schema(description = "Set when an admin must look at the order") OrderReviewReason orderReviewReason,
        PaymentStatus status,
        PaymentPlatform platform,
        String paypalOrderId,
        String paypalCaptureId,
        String payerId,
        String payerEmail,
        MoneyResponse amount,
        MoneyResponse capturedAmount,
        MoneyResponse refundedAmount,
        @Schema(description = "False for a duplicate payment") boolean settlesOrder,
        String failureReason,
        Instant capturedAt,
        @Schema(description = "Chargeback or reversal") Instant reversedAt,
        List<RefundResponse> refunds,
        Instant createdAt,
        Instant updatedAt
) {
}
