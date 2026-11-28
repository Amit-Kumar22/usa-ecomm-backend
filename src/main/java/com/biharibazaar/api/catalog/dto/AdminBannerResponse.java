package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.domain.Banner;

import java.time.Instant;

public record AdminBannerResponse(
        String publicId,
        String title,
        String subtitle,
        String imageAssetId,
        String imageUrl,
        Banner.Placement placement,
        Banner.LinkType linkType,
        String linkTarget,
        int sortOrder,
        Instant startsAt,
        Instant endsAt,
        boolean active,
        boolean live,
        Instant createdAt,
        Instant updatedAt
) {
}
