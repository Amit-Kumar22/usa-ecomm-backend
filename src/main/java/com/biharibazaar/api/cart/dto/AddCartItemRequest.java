package com.biharibazaar.api.cart.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(name = "AddCartItemRequest")
public record AddCartItemRequest(
        @Schema(description = "Variant publicId", example = "4f1c2a9e-7b1d-4c55-9a0e-2d3c4b5a6f70")
        @NotBlank @Size(max = 36) String variantId,
        @Schema(description = "Added to the quantity already in the cart", example = "2") @NotNull @Min(1) @Max(99) Integer quantity
) {
}
