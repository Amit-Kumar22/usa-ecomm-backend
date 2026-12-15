package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * A size chart: one row per size, one value per measurement column.
 */
@Schema(name = "SizeChart", description = "One row per size; each row has one value per column")
public record SizeChartDto(
        @Schema(example = "IN") @NotNull Unit unit,
        @Schema(example = "[\"Bust\",\"Waist\",\"Hip\",\"Length\"]")
        @NotEmpty @Size(max = 8) List<@NotBlank @Size(max = 30) String> columns,
        @NotEmpty @Size(max = 30) List<@NotNull @Valid Row> rows
) {

    public enum Unit {
        /** Inches. */
        IN,
        /** Centimetres. */
        CM
    }

    @Schema(name = "SizeChartRow")
    public record Row(
            @Schema(example = "M") @NotBlank @Size(max = 20) String size,
            @Schema(example = "[\"36\",\"30\",\"38\",\"42\"]") @NotEmpty @Size(max = 8)
            List<@NotBlank @Size(max = 20) String> values
    ) {
    }
}
