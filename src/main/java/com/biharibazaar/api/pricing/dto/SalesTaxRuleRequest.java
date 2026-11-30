package com.biharibazaar.api.pricing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

@Schema(name = "SalesTaxRuleRequest")
public record SalesTaxRuleRequest(
        @Schema(example = "6.625") @NotNull @DecimalMin("0") @DecimalMax("30") @Digits(integer = 2, fraction = 4)
        BigDecimal ratePercent,
        @Schema(description = "Also tax shipping and packaging", example = "true") @NotNull Boolean shippingTaxable,
        @Schema(description = "Also tax import duties and customs fees", example = "false") @NotNull Boolean dutiesTaxable,
        @Schema(description = "Enable only where the business is registered to collect sales tax", example = "true")
        @NotNull Boolean enabled
) {
}
