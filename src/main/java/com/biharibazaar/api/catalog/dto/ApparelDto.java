package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.domain.Gender;
import com.biharibazaar.api.catalog.domain.StitchType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

/**
 * Clothing details. Sent and returned only for APPAREL products.
 */
@Schema(name = "ApparelDetails", description = "Clothing details; only for productType APPAREL")
public record ApparelDto(
        @Schema(example = "WOMEN") Gender gender,
        @Schema(description = "Main fabric, used for filters", example = "Silk") @Size(max = 80) String fabric,
        @Schema(description = "Fibre content for the label and customs. Required to publish", example = "100% silk")
        @Size(max = 200) String fabricComposition,
        @Schema(example = "Zari and gota patti") @Size(max = 120) String workType,
        @Schema(example = "Lehenga, choli and dupatta") @Size(max = 200) String setContents,
        @Schema(example = "SEMI_STITCHED") StitchType stitchType,
        @Schema(description = "Required to publish", example = "Dry clean only") @Size(max = 500) String careInstructions,
        @Valid SizeChartDto sizeChart
) {
}
