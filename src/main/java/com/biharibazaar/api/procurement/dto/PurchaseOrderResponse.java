package com.biharibazaar.api.procurement.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.procurement.domain.PurchaseOrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Schema(name = "PurchaseOrder")
public record PurchaseOrderResponse(
        String publicId,
        @Schema(example = "PO-2026-000001") String poNumber,
        PurchaseOrderStatus status,
        String supplierId,
        String supplierName,
        String warehouseCode,
        LocalDate expectedDate,
        MoneyResponse total,
        String notes,
        Instant sentAt,
        Instant cancelledAt,
        String cancelReason,
        List<Item> items,
        List<Receipt> receipts,
        Instant createdAt,
        Instant updatedAt
) {

    @Schema(name = "PurchaseOrderItem")
    public record Item(String publicId, String variantId, String sku, String productName, String variantName,
                       int qtyOrdered, int qtyReceived, int qtyRemaining, MoneyResponse unitCost, MoneyResponse lineTotal) {
    }

    @Schema(name = "PurchaseOrderReceipt")
    public record Receipt(String publicId, String grnNumber, Instant receivedAt) {
    }
}
