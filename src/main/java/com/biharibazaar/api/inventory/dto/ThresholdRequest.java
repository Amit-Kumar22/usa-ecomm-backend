package com.biharibazaar.api.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ThresholdRequest(@Schema(example = "15") @NotNull @Min(0) @Max(100000) Integer lowStockThreshold) {
}
