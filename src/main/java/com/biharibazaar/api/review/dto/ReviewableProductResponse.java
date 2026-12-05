package com.biharibazaar.api.review.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "ReviewableProduct", description = "A delivered product you have not reviewed yet")
public record ReviewableProductResponse(String productId, String slug, String name, String imageUrl) {
}
