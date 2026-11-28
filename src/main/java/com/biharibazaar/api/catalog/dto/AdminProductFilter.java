package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.domain.ProductStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

public record AdminProductFilter(
        @Schema(description = "Substring of name, slug or SKU") @Size(max = 100) String q,
        ProductStatus status,
        @Schema(description = "Category publicId") String categoryId
) {
}
