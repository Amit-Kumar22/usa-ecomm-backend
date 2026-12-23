package com.biharibazaar.api.preorder.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

@Schema(name = "PreorderSettingsRequest")
public record PreorderSettingsRequest(
        @Schema(description = "Sell this variant on pre-order while it has no stock") @NotNull Boolean enabled,
        @Schema(description = "Expected dispatch date shown to customers", example = "2027-03-15") LocalDate shipsOn,
        @Schema(description = "Units that can be pre-ordered in total", example = "50") @NotNull @Min(0) @Max(100000)
        Integer maxQuantity,
        @Schema(example = "New harvest arrives in March") @Size(max = 300) String note
) {
}
