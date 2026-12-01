package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.order.domain.OrderPaymentStatus;
import com.biharibazaar.api.order.domain.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;

public record AdminOrderFilter(
        OrderStatus status,
        OrderPaymentStatus paymentStatus,
        @Schema(description = "Placed at or after (UTC)", example = "2026-12-01T00:00:00Z")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
        @Schema(description = "Placed before (UTC)", example = "2027-01-01T00:00:00Z")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
        @Schema(description = "Part of the customer's name, email or phone") @Size(max = 100) String customer,
        @Schema(example = "ORD-2026-000001") @Size(max = 32) String orderNumber,
        @Schema(description = "Destination country", example = "US")
        @Pattern(regexp = "^[A-Z]{2}$", message = "must be a two-letter country code") String country,
        @Schema(description = "Destination state", example = "NJ")
        @Pattern(regexp = "^[A-Z]{2}$", message = "must be a two-letter state code") String state,
        @Schema(description = "true: only orders that were flagged for an admin to check") Boolean flagged
) {
}
