package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "AdminCategory")
public record AdminCategoryResponse(
        String publicId,
        String slug,
        String name,
        String description,
        String parentId,
        String imageAssetId,
        String imageUrl,
        int sortOrder,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
