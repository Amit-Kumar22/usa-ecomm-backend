package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "CategoryRequest")
public record CategoryRequest(
        @Schema(example = "Sweets & Snacks") @NotBlank @Size(max = 120) String name,
        @Schema(description = "Generated from the name when omitted; changing it breaks old links", example = "sweets-snacks")
        @Size(max = 80) String slug,
        @Size(max = 5000) String description,
        @Schema(description = "Parent category publicId; omit for a top-level category") String parentId,
        @Schema(description = "READY media asset publicId") String imageAssetId,
        @Schema(example = "10") Integer sortOrder,
        @Schema(example = "true") Boolean active
) {
}
