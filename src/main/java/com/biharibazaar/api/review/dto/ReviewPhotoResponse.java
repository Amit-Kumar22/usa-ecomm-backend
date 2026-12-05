package com.biharibazaar.api.review.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "ReviewPhoto")
public record ReviewPhotoResponse(
        String photoId,
        @Schema(description = "Where to load the image. Public only once the review is approved") String url
) {
}
