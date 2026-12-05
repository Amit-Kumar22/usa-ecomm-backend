package com.biharibazaar.api.notification.dto;

import com.biharibazaar.api.notification.domain.InAppReference;
import com.biharibazaar.api.notification.domain.NotificationTemplate;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "InAppNotification")
public record InAppNotificationResponse(
        String id,
        @Schema(description = "What happened, e.g. ORDER_SHIPPED") NotificationTemplate type,
        @Schema(example = "Order ORD-2026-000123 shipped") String title,
        String body,
        @Schema(description = "Storefront path to open, e.g. /account/orders/{orderId}") String link,
        @Schema(description = "What it is about, for the app's own screens") InAppReference referenceType,
        String referenceId,
        boolean read,
        Instant createdAt
) {
}
