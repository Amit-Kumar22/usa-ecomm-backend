package com.biharibazaar.api.inventory.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.inventory.domain.AdjustmentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "StockAdjustment")
public record AdjustmentResponse(
        String publicId,
        String batchId,
        String batchNo,
        String sku,
        int quantityDelta,
        @Schema(description = "|delta| x unit cost, INR") MoneyResponse value,
        String reason,
        AdjustmentStatus status,
        String requestedBy,
        String decidedBy,
        Instant decidedAt,
        String decisionNote,
        Instant createdAt
) {
}
