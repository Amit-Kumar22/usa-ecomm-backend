package com.biharibazaar.api.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "OrderReasonRequest")
public record OrderReasonRequest(
        @Schema(description = "Saved in the order's history; not shown to the customer", example = "Checking the address")
        @NotBlank @Size(max = 500) String reason
) {
}
