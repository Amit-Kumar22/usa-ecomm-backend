package com.biharibazaar.api.cms.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "StaticPage")
public record StaticPageResponse(
        @Schema(example = "shipping-policy") String slug,
        String title,
        @Schema(description = "Markdown") String body,
        String seoTitle,
        String seoDescription,
        boolean published,
        Instant publishedAt,
        Instant updatedAt
) {
}
