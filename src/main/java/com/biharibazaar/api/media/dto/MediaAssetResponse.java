package com.biharibazaar.api.media.dto;

import com.biharibazaar.api.media.domain.MediaAsset;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "MediaAsset")
public record MediaAssetResponse(
        @Schema(example = "7c9e6679-7425-40de-944b-e07fc1f90ae7") String publicId,
        @Schema(example = "images/2026/11/1f0c2d1e-5a6b-4c7d-8e9f-0a1b2c3d4e5f.webp") String key,
        @Schema(example = "https://cdn.example.com/images/2026/11/1f0c2d1e-5a6b-4c7d-8e9f-0a1b2c3d4e5f.webp") String url,
        @Schema(example = "image/webp") String contentType,
        @Schema(example = "184320") long sizeBytes,
        @Schema(example = "READY") MediaAsset.Status status,
        Instant createdAt
) {
}
