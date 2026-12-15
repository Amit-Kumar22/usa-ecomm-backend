package com.biharibazaar.api.procurement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

@Schema(name = "GoodsReceiptRequest", description = "Each line creates a QC-pending batch")
public record GoodsReceiptRequest(
        @Schema(description = "Purchase order publicId") @NotBlank String purchaseOrderId,
        @Size(max = 1000) String notes,
        @NotEmpty @Size(max = 200) List<@Valid Line> lines
) {

    @Schema(name = "GoodsReceiptLine")
    public record Line(
            @Schema(description = "Purchase order item publicId") @NotBlank String purchaseOrderItemId,
            @Schema(example = "120") @NotNull @Positive Integer quantity,
            @Schema(example = "THK-2611-A") @NotBlank
            @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9/_.-]{0,63}$", message = "must be 1-64 letters, digits or / _ . -")
            String batchNo,
            @Schema(example = "2026-11-20") LocalDate manufacturingDate,
            @Schema(description = "Required for food; leave out for clothing", example = "2027-02-18") LocalDate expiryDate
    ) {
    }
}
