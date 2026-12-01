package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.order.domain.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(name = "StatusOverrideRequest")
public record StatusOverrideRequest(
        @Schema(example = "IN_TRANSIT") @NotNull OrderStatus status,
        @Schema(example = "Marked as delivered by mistake") @NotBlank @Size(min = 10, max = 500) String reason
) {
}
