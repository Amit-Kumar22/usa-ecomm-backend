package com.biharibazaar.api.procurement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(name = "PurchaseOrderRequest", description = "Create or replace a DRAFT purchase order. Unit costs in INR.")
public record PurchaseOrderRequest(
        @Schema(description = "Supplier publicId") @NotBlank String supplierId,
        @Schema(description = "Warehouse code; defaults to the origin warehouse", example = "IN-BR-PAT-01") @Size(max = 32) String warehouse,
        @Schema(example = "2026-12-05") LocalDate expectedDate,
        @Size(max = 1000) String notes,
        @NotEmpty @Size(max = 200) List<@Valid Item> items
) {

    @Schema(name = "PurchaseOrderItemRequest")
    public record Item(
            @Schema(description = "Variant publicId") @NotBlank String variantId,
            @Schema(example = "200") @NotNull @Positive @Max(1000000) Integer quantity,
            @Schema(example = "120.00") @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal unitCost
    ) {
    }
}
