package com.biharibazaar.api.settings.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(name = "StoreSettingsRequest", description = "Every field is replaced. Amounts are USD.")
public record StoreSettingsRequest(
        @Schema(description = "Least goods value per order; 0 for none", example = "25.00")
        @NotNull @DecimalMin("0.00") @Digits(integer = 6, fraction = 2) BigDecimal minOrderValue,
        @Schema(description = "Goods value from which STANDARD shipping is free; null for never", example = "150.00")
        @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal freeShippingThreshold,
        @Schema(description = "How long stock is held for an unpaid order, 5 to 120 minutes", example = "15")
        @NotNull @Min(5) @Max(120) Integer reservationTtlMinutes,
        @Schema(example = "support@example.com") @NotBlank @Email @Size(max = 254) String supportEmail,
        @Schema(description = "WhatsApp number in E.164; null for none", example = "+919876543210")
        @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "must be in E.164, e.g. +919876543210") String supportWhatsapp
) {
}
