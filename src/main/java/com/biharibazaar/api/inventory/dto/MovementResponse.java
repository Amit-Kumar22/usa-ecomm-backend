package com.biharibazaar.api.inventory.dto;

import com.biharibazaar.api.inventory.domain.MovementType;
import com.biharibazaar.api.inventory.domain.ReferenceType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "StockMovement")
public record MovementResponse(
        String publicId,
        MovementType type,
        String sku,
        String batchId,
        String batchNo,
        String warehouseCode,
        int quantity,
        int availableDelta,
        int reservedDelta,
        int damagedDelta,
        int availableAfter,
        int reservedAfter,
        ReferenceType referenceType,
        String referenceId,
        String reason,
        @Schema(description = "User public id, or 'system'") String actor,
        Instant occurredAt
) {
}
