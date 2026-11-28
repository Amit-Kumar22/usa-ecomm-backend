package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "CollectionRequest")
public record CollectionRequest(
        @Schema(example = "Chhath Special") @NotBlank @Size(max = 120) String name,
        @Schema(example = "chhath-special") @Size(max = 80) String slug,
        @Size(max = 5000) String description,
        String imageAssetId,
        @Schema(description = "Show as a rail on the home screen", example = "true") Boolean showOnHome,
        Integer sortOrder,
        Boolean active
) {
}
