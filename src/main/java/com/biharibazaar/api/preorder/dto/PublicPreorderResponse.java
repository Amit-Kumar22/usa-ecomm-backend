package com.biharibazaar.api.preorder.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

@Schema(name = "PublicPreorder", description = "Show a Pre-order button instead of Out of stock when available is true")
public record PublicPreorderResponse(String variantId, @Schema(description = "Can be pre-ordered now") boolean available,
                                     LocalDate shipsOn, String note,
                                     @Schema(description = "Units left to pre-order") long remaining) {
}
