package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "PriceBreakdown", description = "USD. total = itemsSubtotal - itemDiscount - comboDiscount - couponDiscount + "
        + "shippingFee + "
        + "packagingFee + importDuties + customsFees + salesTax - pointsDiscount - storeCredit. total is what PayPal charges")
public record PricingResponse(
        @Schema(description = "Goods at regular (compare-at) prices") MoneyResponse itemsSubtotal,
        MoneyResponse itemDiscount,
        @Schema(description = "Saving from combo offers (buy-together deals)") MoneyResponse comboDiscount,
        MoneyResponse couponDiscount,
        MoneyResponse shippingFee,
        boolean freeShippingApplied,
        MoneyResponse packagingFee,
        @Schema(description = "Estimated US import duties, paid by us on delivery (DDP)") MoneyResponse importDuties,
        MoneyResponse customsFees,
        @Schema(description = "Estimated US sales tax") MoneyResponse salesTax,
        @Schema(description = "Loyalty points used, as money") MoneyResponse pointsDiscount,
        @Schema(description = "Store credit used (gift cards, goodwill)") MoneyResponse storeCredit,
        MoneyResponse total
) {
}
