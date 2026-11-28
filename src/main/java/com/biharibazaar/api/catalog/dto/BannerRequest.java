package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.domain.Banner;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

@Schema(name = "BannerRequest", description = "startsAt/endsAt are UTC instants; omit for no limit")
public record BannerRequest(
        @Schema(example = "Chhath Puja specials") @NotBlank @Size(max = 120) String title,
        @Size(max = 255) String subtitle,
        @Schema(description = "READY media asset publicId") @NotBlank String imageAssetId,
        @Schema(example = "HOME_HERO") @NotNull Banner.Placement placement,
        @Schema(example = "COLLECTION") @NotNull Banner.LinkType linkType,
        @Schema(example = "chhath-special") @Size(max = 512) String linkTarget,
        Integer sortOrder,
        @Schema(example = "2026-11-01T00:00:00Z") Instant startsAt,
        @Schema(example = "2026-11-10T00:00:00Z") Instant endsAt,
        Boolean active
) {
}
