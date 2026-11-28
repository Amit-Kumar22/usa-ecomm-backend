package com.biharibazaar.api.inventory.dto;

import com.biharibazaar.api.inventory.domain.MovementType;
import com.biharibazaar.api.inventory.domain.ReferenceType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record MovementFilter(
        @Schema(example = "THK-500G") @Size(max = 40) String sku,
        @Schema(description = "Batch publicId") String batchId,
        MovementType type,
        ReferenceType referenceType,
        @Size(max = 64) String referenceId,
        @Schema(example = "2026-11-01T00:00:00Z") Instant from,
        @Schema(example = "2026-12-01T00:00:00Z") Instant to
) {
}
