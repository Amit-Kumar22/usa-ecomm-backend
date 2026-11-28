package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "ProductImageCreateRequest")
public record ProductImageCreateRequest(
        @Schema(description = "READY media asset publicId") @NotBlank String mediaAssetId,
        @Schema(description = "Variant publicId for a variant-specific image") String variantId,
        @Schema(example = "Gaya Thekua, 500 g pack") @NotBlank @Size(max = 255) String altText,
        @Schema(example = "0") Integer sortOrder
) {
}
