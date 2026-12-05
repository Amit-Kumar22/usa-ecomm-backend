package com.biharibazaar.api.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "NotificationPreferences")
public record NotificationPreferencesResponse(
        @Schema(description = "Order, payment and account emails are always sent", example = "true") boolean orderEmails,
        @Schema(description = "Offers and cart reminders by email") boolean marketingEmails,
        Instant marketingConsentUpdatedAt,
        @Schema(description = "Order updates on the phone app") boolean pushOrderUpdates,
        @Schema(description = "Offers and reminders on the phone app") boolean pushMarketing,
        @Schema(description = "Shipping and delivery texts to the phone number on the profile") boolean smsOrderUpdates,
        @Schema(description = "False when the server sends no push notifications") boolean pushAvailable,
        @Schema(description = "False when the server sends no SMS, or the profile has no phone number") boolean smsAvailable
) {
}
