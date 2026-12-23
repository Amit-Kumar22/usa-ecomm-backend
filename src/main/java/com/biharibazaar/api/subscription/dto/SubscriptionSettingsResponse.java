package com.biharibazaar.api.subscription.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "SubscriptionSettings")
public record SubscriptionSettingsResponse(boolean enabled, int payWithinDays, int maxActivePerCustomer) {
}
