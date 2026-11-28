package com.biharibazaar.api.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(name = "StockAdjustmentRequest",
        description = "Positive adds units, negative removes. Above the value threshold it waits for ADMIN approval.")
public record AdjustmentRequest(
        @Schema(description = "Batch publicId") @NotBlank String batchId,
        @Schema(example = "-2") @NotNull @Min(-100000) @Max(100000) Integer quantityDelta,
        @Schema(example = "Cycle count found 2 fewer packets") @NotBlank @Size(max = 500) String reason
) {
}
