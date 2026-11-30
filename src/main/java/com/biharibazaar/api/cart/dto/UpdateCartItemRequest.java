package com.biharibazaar.api.cart.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(name = "UpdateCartItemRequest")
public record UpdateCartItemRequest(
        @Schema(description = "The new total quantity", example = "3") @NotNull @Min(1) @Max(99) Integer quantity
) {
}
