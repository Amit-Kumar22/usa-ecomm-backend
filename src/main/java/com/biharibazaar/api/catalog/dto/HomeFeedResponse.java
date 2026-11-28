package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "HomeFeed", description = "Everything the storefront home screen needs in one call")
public record HomeFeedResponse(
        List<BannerResponse> heroBanners,
        List<BannerResponse> stripBanners,
        List<CategoryNodeResponse> categories,
        List<HomeCollection> collections,
        List<ProductSummaryResponse> bestSellers
) {

    @Schema(name = "HomeCollection")
    public record HomeCollection(
            @Schema(example = "chhath-special") String slug,
            @Schema(example = "Chhath Special") String name,
            String description,
            String imageUrl,
            List<ProductSummaryResponse> products
    ) {
    }
}
