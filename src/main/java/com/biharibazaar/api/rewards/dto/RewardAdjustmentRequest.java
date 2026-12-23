package com.biharibazaar.api.rewards.dto;

import com.biharibazaar.api.rewards.domain.RewardKind;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(name = "RewardAdjustmentRequest", description = "Adds (positive) or takes (negative) points or store credit")
public record RewardAdjustmentRequest(
        @NotNull RewardKind kind,
        @Schema(description = "POINTS: whole points, e.g. 500 or -200. STORE_CREDIT: USD, e.g. 10.00 or -5.00",
                example = "500") @NotNull @Digits(integer = 9, fraction = 2) BigDecimal amount,
        @Schema(description = "Why; shown to the customer", example = "Sorry for the late delivery")
        @NotBlank @Size(max = 300) String note
) {
}
