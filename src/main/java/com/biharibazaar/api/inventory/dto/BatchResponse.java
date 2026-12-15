package com.biharibazaar.api.inventory.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.inventory.domain.BatchStatus;
import com.biharibazaar.api.inventory.domain.QcStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;

@Schema(name = "StockBatch")
public record BatchResponse(
        String publicId,
        @Schema(example = "THK-2611-A") String batchNo,
        String variantId,
        @Schema(example = "THK-500G") String sku,
        String productName,
        String variantName,
        @Schema(example = "IN-BR-PAT-01") String warehouseCode,
        LocalDate manufacturingDate,
        LocalDate expiryDate,
        @Schema(description = "Days from today (warehouse time) to expiry; null when the goods do not expire", example = "84")
        Long daysToExpiry,
        int qtyReceived,
        @Schema(description = "Good stock on hand, including reserved") int qtyAvailable,
        int qtyReserved,
        int qtyDamaged,
        @Schema(description = "qtyAvailable - qtyReserved") int qtyFree,
        @Schema(description = "QC passed, active and enough shelf life at delivery") boolean sellable,
        @Schema(description = "INR") MoneyResponse unitCost,
        QcStatus qcStatus,
        String qcNotes,
        Instant qcCheckedAt,
        BatchStatus status,
        Instant createdAt
) {
}
