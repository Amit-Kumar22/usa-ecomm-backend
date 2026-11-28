package com.biharibazaar.api.catalog.dto;

import java.time.Instant;
import java.util.List;

public record AdminCollectionResponse(
        String publicId,
        String slug,
        String name,
        String description,
        String imageAssetId,
        String imageUrl,
        boolean showOnHome,
        int sortOrder,
        boolean active,
        List<String> productIds,
        Instant createdAt,
        Instant updatedAt
) {
}
