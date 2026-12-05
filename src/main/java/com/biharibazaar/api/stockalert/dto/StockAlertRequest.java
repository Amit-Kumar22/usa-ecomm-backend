package com.biharibazaar.api.stockalert.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "StockAlertRequest")
public record StockAlertRequest(
        @Schema(description = "Variant publicId of an out-of-stock variant") @NotBlank @Size(max = 36) String variantId
) {
}
