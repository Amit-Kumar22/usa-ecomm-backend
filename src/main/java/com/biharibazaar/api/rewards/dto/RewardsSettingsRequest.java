package com.biharibazaar.api.rewards.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

@Schema(name = "RewardsSettings", description = "Store-wide rewards rules. Everything starts switched off")
public record RewardsSettingsRequest(
        @NotNull Boolean pointsEnabled,
        @Schema(description = "Points earned per USD 1 of goods (after discounts) once delivered", example = "1")
        @NotNull @Min(0) @Max(1000) Integer earnPointsPerDollar,
        @Schema(description = "Points worth USD 1 at checkout", example = "100") @NotNull @Min(1) @Max(100000)
        Integer redeemPointsPerDollar,
        @Schema(example = "100") @NotNull @Min(0) Integer minRedeemPoints,
        @Schema(description = "Most of an order total points may pay", example = "50") @NotNull @Min(0) @Max(100)
        Integer maxRedeemPercent,
        @Schema(description = "Points lapse after this many days without earning or using; empty = never",
                example = "365") @Min(1) Integer expireAfterInactiveDays,
        @NotNull Boolean storeCreditEnabled,
        @NotNull Boolean referralEnabled,
        @Schema(example = "500") @NotNull @Min(0) Integer referrerRewardPoints,
        @Schema(example = "500") @NotNull @Min(0) Integer refereeRewardPoints,
        @Schema(description = "USD goods value the friend's first order needs", example = "25.00")
        @NotNull @DecimalMin("0") @Digits(integer = 6, fraction = 2) BigDecimal referralMinOrder,
        @Schema(description = "Give back points and store credit used on a fully refunded order") @NotNull
        Boolean restoreOnFullRefund
) {
}
