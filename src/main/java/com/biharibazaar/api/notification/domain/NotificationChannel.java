package com.biharibazaar.api.notification.domain;

/**
 * How a queued message is delivered. In-app messages are stored directly in {@link InAppNotification}.
 */
public enum NotificationChannel {
    EMAIL,
    PUSH,
    SMS
}
