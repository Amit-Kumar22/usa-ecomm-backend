package com.biharibazaar.api.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(name = "WriteOffRequest")
public record WriteOffRequest(
        @Schema(example = "DAMAGE") @NotNull @Pattern(regexp = "^(DAMAGE|EXPIRED)$", message = "must be DAMAGE or EXPIRED")
        String type,
        @Schema(example = "3") @NotNull @Positive Integer quantity,
        @Schema(example = "Packets crushed in storage") @NotBlank @Size(max = 500) String reason
) {
}
