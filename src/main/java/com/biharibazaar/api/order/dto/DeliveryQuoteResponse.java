package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(name = "DeliveryQuote", description = "Shipping options for one product to a US state, before checkout")
public record DeliveryQuoteResponse(
        @Schema(example = "NJ") String state,
        @Schema(description = "Free shipping applies at checkout from this order value; null when there is none")
        MoneyResponse freeShippingThreshold,
        @Schema(description = "Cheapest first. Empty when the state is not served or the item is too heavy")
        List<Option> options
) {

    @Schema(name = "DeliveryQuoteOption")
    public record Option(
            ServiceLevel serviceLevel,
            @Schema(description = "Shipping for this quantity alone; the cart may cost less per item") MoneyResponse fee,
            int minBusinessDays,
            int maxBusinessDays,
            @Schema(example = "7–12 business days") String label,
            @Schema(description = "Earliest arrival if ordered today (US Eastern), skipping weekends") LocalDate arrivesFrom,
            @Schema(description = "Latest arrival if ordered today") LocalDate arrivesBy
    ) {
    }
}
