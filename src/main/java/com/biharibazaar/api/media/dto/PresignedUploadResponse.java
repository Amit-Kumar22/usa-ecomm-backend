package com.biharibazaar.api.media.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.Map;

@Schema(name = "PresignedUpload",
        description = "PUT the file to uploadUrl with exactly these headers, then call POST /admin/media/{assetId}/complete")
public record PresignedUploadResponse(
        String assetId,
        String uploadUrl,
        @Schema(example = "PUT") String method,
        Map<String, String> headers,
        Instant expiresAt
) {
}
