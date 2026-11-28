package com.biharibazaar.api.procurement.dto;

import com.biharibazaar.api.inventory.dto.BatchResponse;
import com.biharibazaar.api.procurement.domain.PurchaseOrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "GoodsReceipt")
public record GoodsReceiptResponse(
        String publicId,
        @Schema(example = "GRN-2026-000001") String grnNumber,
        String purchaseOrderId,
        String poNumber,
        PurchaseOrderStatus purchaseOrderStatus,
        Instant receivedAt,
        String notes,
        List<BatchResponse> batches
) {
}
