package com.biharibazaar.api.settings.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "StoreInfo", description = "What the storefront shows in its header, footer and cart")
public record StoreInfoResponse(
        String supportEmail,
        @Schema(description = "E.164, for a wa.me link; null when not offered") String supportWhatsapp,
        @Schema(description = "Least goods value per order; 0.00 for none") MoneyResponse minOrderValue,
        @Schema(description = "STANDARD shipping is free from this goods value; null for never")
        MoneyResponse freeShippingThreshold
) {
}
