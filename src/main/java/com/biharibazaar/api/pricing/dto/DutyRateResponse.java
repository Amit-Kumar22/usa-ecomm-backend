package com.biharibazaar.api.pricing.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(name = "DutyRate")
public record DutyRateResponse(String publicId, @Schema(example = "190590") String hsCode,
                               @Schema(example = "12.5") BigDecimal ratePercent, String description, Instant updatedAt) {
}
