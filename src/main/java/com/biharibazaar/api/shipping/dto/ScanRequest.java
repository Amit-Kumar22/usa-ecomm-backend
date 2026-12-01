package com.biharibazaar.api.shipping.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "ScanRequest")
public record ScanRequest(
        @Schema(description = "Scanned SKU or barcode", example = "THK-500G") @NotBlank @Size(max = 64) String code,
        @Schema(description = "Needed when the item comes from more than one batch", example = "THK-2611-A")
        @Size(max = 64) String batchNo,
        @Schema(description = "Default 1", example = "1") @Min(1) @Max(99) Integer quantity
) {
}
