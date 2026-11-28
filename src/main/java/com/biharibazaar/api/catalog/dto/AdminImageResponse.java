package com.biharibazaar.api.catalog.dto;

public record AdminImageResponse(
        String publicId,
        String mediaAssetId,
        String url,
        String variantId,
        String altText,
        int sortOrder
) {
}
