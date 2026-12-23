package com.biharibazaar.api.giftcard.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

@Schema(name = "GiftCardSettingsRequest")
public record GiftCardSettingsRequest(
        @Schema(description = "Customers can buy gift cards on the website") @NotNull Boolean purchaseEnabled,
        @Schema(example = "10.00") @NotNull @DecimalMin("1.00") @Digits(integer = 6, fraction = 2) BigDecimal minAmount,
        @Schema(example = "500.00") @NotNull @DecimalMin("1.00") @Digits(integer = 6, fraction = 2) BigDecimal maxAmount,
        @Schema(description = "Amount buttons, USD", example = "[25, 50, 100]") @NotNull @Size(max = 8)
        List<@NotNull @DecimalMin("1.00") @Digits(integer = 6, fraction = 2) BigDecimal> presetAmounts,
        @Schema(description = "Days a new card stays valid; empty = never expires", example = "365") @Min(1)
        Integer validityDays
) {
}
