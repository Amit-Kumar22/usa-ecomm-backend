package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "ProductImageUpdateRequest")
public record ProductImageUpdateRequest(
        String variantId,
        @NotBlank @Size(max = 255) String altText,
        Integer sortOrder
) {
}
