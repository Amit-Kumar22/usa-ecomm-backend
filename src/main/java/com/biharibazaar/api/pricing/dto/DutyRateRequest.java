package com.biharibazaar.api.pricing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(name = "DutyRateRequest")
public record DutyRateRequest(
        @Schema(description = "4, 6, 8 or 10 digits; dots are optional. The longest match is used", example = "1905.90")
        @NotBlank @Pattern(regexp = "^\\d{4}(\\.?\\d{2}){0,3}$", message = "must have 4, 6, 8 or 10 digits") String hsCode,
        @Schema(description = "Total duty for goods from India, including any additional tariffs", example = "12.5")
        @NotNull @DecimalMin("0") @DecimalMax("500") @Digits(integer = 3, fraction = 4) BigDecimal ratePercent,
        @Schema(example = "Bakery products") @Size(max = 255) String description
) {
}
