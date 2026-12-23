package com.biharibazaar.api.subscription.dto;

import com.biharibazaar.api.subscription.domain.SubscriptionStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Schema(name = "Subscription")
public record SubscriptionResponse(String subscriptionId, String planId, String planName, String planSlug,
                                   int intervalDays, SubscriptionStatus status, LocalDate nextBoxOn, int boxes,
                                   @Schema(description = "Latest first, up to 6") List<Box> recentBoxes,
                                   @Schema(description = "Staff only") String customerId, Instant createdAt,
                                   Instant cancelledAt) {

    public record Box(String boxId, int number, LocalDate dueOn,
                      @Schema(description = "Use at checkout; null when the plan has no discount") String couponCode,
                      LocalDate couponValidUntil, int itemsAdded, int itemsMissing,
                      @Schema(description = "Order placed with this box's coupon") String orderNumber) {
    }
}
