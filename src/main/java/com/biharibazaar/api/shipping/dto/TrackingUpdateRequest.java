package com.biharibazaar.api.shipping.dto;

import com.biharibazaar.api.shipping.domain.ShipmentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

@Schema(name = "TrackingUpdateRequest")
public record TrackingUpdateRequest(
        @Schema(description = "IN_TRANSIT, CUSTOMS_CLEARANCE, OUT_FOR_DELIVERY, DELIVERED, DELIVERY_FAILED or "
                + "RETURNED_TO_ORIGIN", example = "IN_TRANSIT") @NotNull ShipmentStatus status,
        @Schema(description = "Shown to the customer", example = "Arrived at the New York hub")
        @NotBlank @Size(max = 255) String description,
        @Schema(example = "New York, US") @Size(max = 120) String location,
        @Schema(description = "When it happened (UTC). Default now", example = "2026-12-05T10:30:00Z") Instant occurredAt
) {
}
