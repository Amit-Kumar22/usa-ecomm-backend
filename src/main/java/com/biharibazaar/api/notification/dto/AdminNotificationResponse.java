package com.biharibazaar.api.notification.dto;

import com.biharibazaar.api.notification.domain.NotificationCategory;
import com.biharibazaar.api.notification.domain.NotificationChannel;
import com.biharibazaar.api.notification.domain.NotificationStatus;
import com.biharibazaar.api.notification.domain.NotificationTemplate;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "AdminNotification", description = "A queued message. Its content is never shown.")
public record AdminNotificationResponse(
        String id,
        @Schema(description = "Customer publicId; null for staff alerts") String userId,
        NotificationChannel channel,
        NotificationTemplate template,
        NotificationCategory category,
        @Schema(description = "Email address or phone number; null for push") String recipient,
        String subject,
        NotificationStatus status,
        int attempts,
        String lastError,
        Instant nextAttemptAt,
        Instant sentAt,
        Instant createdAt,
        @Schema(description = "True when POST …/retry can send it again") boolean retryable
) {
}
