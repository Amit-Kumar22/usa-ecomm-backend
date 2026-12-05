package com.biharibazaar.api.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(name = "NotificationPreferencesRequest", description = "Every field is required. Order emails cannot be switched off.")
public record NotificationPreferencesRequest(
        @NotNull Boolean marketingEmails,
        @NotNull Boolean pushOrderUpdates,
        @NotNull Boolean pushMarketing,
        @Schema(description = "Needs a phone number on the profile. By switching it on the customer agrees to receive "
                + "order texts; message and data rates may apply; reply STOP to stop.") @NotNull Boolean smsOrderUpdates
) {
}
