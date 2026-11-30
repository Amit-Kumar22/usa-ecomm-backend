package com.biharibazaar.api.payment.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.payment.domain.RefundStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "Refund")
public record RefundResponse(
        String publicId,
        String paymentId,
        @Schema(example = "1JU08902781691411") String paypalRefundId,
        MoneyResponse amount,
        String reason,
        @Schema(description = "PENDING is updated automatically", example = "COMPLETED") RefundStatus status,
        String failureReason,
        @Schema(description = "Admin publicId, or PAYPAL for refunds made in the PayPal dashboard") String requestedBy,
        Instant createdAt
) {
}
