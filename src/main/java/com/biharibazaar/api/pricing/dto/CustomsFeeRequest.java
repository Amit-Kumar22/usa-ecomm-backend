package com.biharibazaar.api.pricing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

@Schema(name = "CustomsFeeRequest")
public record CustomsFeeRequest(
        @Schema(description = "USD per order; 0 for no fee", example = "5.00")
        @NotNull @DecimalMin("0.00") @Digits(integer = 6, fraction = 2) BigDecimal fee
) {
}
