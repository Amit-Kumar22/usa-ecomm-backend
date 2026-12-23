package com.biharibazaar.api.pricealert.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;

@Schema(name = "PriceAlertRequest")
public record PriceAlertRequest(
        @Schema(description = "Variant public id") @NotBlank String variantId,
        @Schema(description = "Optional USD price to wait for; any drop when empty", example = "9.99")
        @DecimalMin("0.01") @Digits(integer = 7, fraction = 2) BigDecimal targetPrice
) {
}
