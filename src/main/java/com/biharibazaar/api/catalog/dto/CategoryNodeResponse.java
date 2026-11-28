package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "CategoryNode")
public record CategoryNodeResponse(
        String publicId,
        @Schema(example = "sweets-snacks") String slug,
        @Schema(example = "Sweets & Snacks") String name,
        String description,
        String imageUrl,
        List<CategoryNodeResponse> children
) {
}
