package com.biharibazaar.api.subscription.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(name = "SubscriptionSettingsRequest")
public record SubscriptionSettingsRequest(
        @Schema(description = "Customers can subscribe, and boxes are prepared") @NotNull Boolean enabled,
        @Schema(description = "Days a box's coupon works", example = "7") @NotNull @Min(1) @Max(60) Integer payWithinDays,
        @Schema(example = "3") @NotNull @Min(1) @Max(20) Integer maxActivePerCustomer
) {
}
