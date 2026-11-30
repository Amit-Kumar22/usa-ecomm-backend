package com.biharibazaar.api.pricing.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(name = "SalesTaxRule")
public record SalesTaxRuleResponse(@Schema(example = "NJ") String stateCode, @Schema(example = "6.625") BigDecimal ratePercent,
                                   boolean shippingTaxable, boolean dutiesTaxable, boolean enabled, Instant updatedAt) {
}
