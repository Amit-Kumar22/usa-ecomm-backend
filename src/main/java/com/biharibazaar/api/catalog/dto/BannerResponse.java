package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.domain.Banner;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Banner")
public record BannerResponse(
        String publicId,
        @Schema(example = "Chhath Puja specials") String title,
        String subtitle,
        String imageUrl,
        @Schema(example = "HOME_HERO") Banner.Placement placement,
        @Schema(example = "COLLECTION") Banner.LinkType linkType,
        @Schema(description = "Slug for PRODUCT/CATEGORY/COLLECTION links, absolute URL for URL links", example = "chhath-special")
        String linkTarget
) {
}
