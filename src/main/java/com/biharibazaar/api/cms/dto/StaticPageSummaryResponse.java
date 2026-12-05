package com.biharibazaar.api.cms.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "StaticPageSummary")
public record StaticPageSummaryResponse(
        String slug,
        String title,
        @Schema(description = "False until an admin has written it") boolean exists,
        boolean published,
        Instant updatedAt
) {
}
