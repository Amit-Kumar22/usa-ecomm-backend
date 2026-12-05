package com.biharibazaar.api.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(name = "ExchangeRateRequest")
public record ExchangeRateRequest(
        @Schema(description = "Rupees for one US dollar", example = "84.25")
        @NotNull @DecimalMin("1.0") @DecimalMax("1000.0") @Digits(integer = 6, fraction = 6) BigDecimal rate,
        @Schema(description = "Used from this date until the next rate", example = "2026-12-01")
        @NotNull LocalDate effectiveDate,
        @Schema(example = "RBI reference rate") @Size(max = 255) String note
) {
}
