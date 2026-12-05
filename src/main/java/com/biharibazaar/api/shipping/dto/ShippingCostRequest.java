package com.biharibazaar.api.shipping.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

@Schema(name = "ShippingCostRequest", description = "What the courier billed us for this parcel")
public record ShippingCostRequest(
        @Schema(example = "3450.00") @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal amount,
        @Schema(description = "USD or INR", example = "INR") @NotNull @Pattern(regexp = "^(USD|INR)$",
                message = "must be USD or INR") String currency
) {
}
