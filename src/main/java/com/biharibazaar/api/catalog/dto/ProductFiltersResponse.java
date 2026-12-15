package com.biharibazaar.api.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Filter choices for a storefront product list.
 */
@Schema(name = "ProductFiltersResponse")
public record ProductFiltersResponse(
        @Schema(description = "Clothing sizes, smallest first") List<Choice> sizes,
        @Schema(description = "Colours, most products first") List<Choice> colours,
        @Schema(description = "Fabrics, most products first") List<Choice> fabrics
) {

    @Schema(name = "FilterChoice")
    public record Choice(@Schema(example = "M") String value,
                         @Schema(description = "Swatch, colours only", example = "#8B1A2B") String hex,
                         @Schema(description = "Matching products", example = "12") long count) {
    }
}
