package com.biharibazaar.api.subscription.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

@Schema(name = "SubscriptionPlan")
public record PlanResponse(String planId, String name, String slug, String description, String imageUrl,
                           int intervalDays, BigDecimal discountPercent, boolean active, List<Item> items,
                           @Schema(description = "Today's prices of the items") MoneyResponse itemsPrice,
                           @Schema(description = "After the plan discount") MoneyResponse boxPrice) {

    public record Item(String variantId, String productName, String variantName, String productSlug, String imageUrl,
                       int quantity, MoneyResponse unitPrice, boolean available) {
    }
}
