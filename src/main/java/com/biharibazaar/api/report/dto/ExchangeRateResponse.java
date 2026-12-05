package com.biharibazaar.api.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Schema(name = "ExchangeRate")
public record ExchangeRateResponse(
        String id,
        @Schema(example = "USD") String baseCurrency,
        @Schema(example = "INR") String quoteCurrency,
        @Schema(example = "84.25") BigDecimal rate,
        LocalDate effectiveDate,
        String note,
        String updatedBy,
        Instant updatedAt
) {
}
