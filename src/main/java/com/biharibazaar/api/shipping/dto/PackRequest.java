package com.biharibazaar.api.shipping.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(name = "PackRequest")
public record PackRequest(
        @Schema(example = "Box M") @Size(max = 64) String boxName,
        @Schema(example = "300") @NotNull @Positive @Max(2000) Integer lengthMm,
        @Schema(example = "200") @NotNull @Positive @Max(2000) Integer widthMm,
        @Schema(example = "150") @NotNull @Positive @Max(2000) Integer heightMm,
        @Schema(description = "Final weight on the scale, including the box", example = "1370")
        @NotNull @Positive @Max(100000) Integer grossWeightG
) {
}
