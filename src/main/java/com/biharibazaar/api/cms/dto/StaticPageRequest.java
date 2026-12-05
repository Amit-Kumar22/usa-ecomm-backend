package com.biharibazaar.api.cms.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(name = "StaticPageRequest")
public record StaticPageRequest(
        @Schema(example = "Shipping policy") @NotBlank @Size(max = 120) String title,
        @Schema(description = "Markdown. The storefront renders it; raw HTML must not be trusted there.",
                example = "## Where we ship\\n\\nWe ship to all 50 US states.")
        @NotBlank @Size(max = 200_000) String body,
        @Size(max = 70) String seoTitle,
        @Size(max = 170) String seoDescription,
        @Schema(description = "Only published pages are public") @NotNull Boolean published
) {
}
