package com.biharibazaar.api.procurement.dto;

import com.biharibazaar.api.procurement.domain.PurchaseOrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

public record PurchaseOrderFilter(
        PurchaseOrderStatus status,
        @Schema(description = "Supplier publicId") String supplierId,
        @Schema(description = "PO number substring") @Size(max = 32) String q
) {
}
