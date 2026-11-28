package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "CategoryRef")
public record CategoryRef(
        @Schema(example = "sweets-snacks") String slug,
        @Schema(example = "Sweets & Snacks") String name
) {
}
