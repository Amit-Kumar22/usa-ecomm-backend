package com.biharibazaar.api.inventory.dto;

import com.biharibazaar.api.inventory.domain.QcStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(name = "QcRequest", description = "FAILED writes the whole batch off as damaged")
public record QcRequest(
        @Schema(example = "PASSED") @NotNull QcStatus result,
        @Schema(example = "Moisture and packaging OK") @Size(max = 500) String notes
) {
}
