package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "ProductImage")
public record ImageResponse(
        String publicId,
        @Schema(example = "https://cdn.example.com/media/2026/11/abc.webp") String url,
        @Schema(example = "Thekua in a jute bag") String altText,
        @Schema(description = "Set when the image belongs to one variant") String variantId
) {
}
