package com.biharibazaar.api.preorder.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

@Schema(name = "PreorderVariant")
public record PreorderVariantResponse(String variantId, String sku, String productName, String variantName,
                                      String productSlug, boolean enabled, LocalDate shipsOn, int maxQuantity,
                                      @Schema(description = "Units pre-ordered and not cancelled") long ordered,
                                      long remaining, String note,
                                      @Schema(description = "True when the variant has no stock now, so new orders "
                                              + "become pre-orders") boolean outOfStock) {
}
