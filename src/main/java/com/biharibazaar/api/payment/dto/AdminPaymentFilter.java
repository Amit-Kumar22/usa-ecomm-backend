package com.biharibazaar.api.payment.dto;

import com.biharibazaar.api.payment.domain.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;

public record AdminPaymentFilter(
        PaymentStatus status,
        @Schema(description = "Created at or after (UTC)", example = "2026-12-01T00:00:00Z")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
        @Schema(description = "Created before (UTC)", example = "2027-01-01T00:00:00Z")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
        @Schema(example = "ORD-2026-000001") @Size(max = 32) String orderNumber,
        @Schema(description = "PayPal order id or capture id") @Size(max = 64) String paypalId
) {
}
