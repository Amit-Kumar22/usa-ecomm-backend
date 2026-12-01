package com.biharibazaar.api.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "CancelOrderRequest")
public record CancelOrderRequest(
        @Schema(example = "Ordered by mistake") @NotBlank @Size(max = 500) String reason
) {
}
