package com.biharibazaar.api.notification.push;

/**
 * Sends push notifications to one device token. Firebase Cloud Messaging today.
 */
public interface PushSender {

    boolean isEnabled();

    /**
     * @return INVALID_TOKEN when the token no longer belongs to an installed app and must be removed
     * @throws com.biharibazaar.api.notification.delivery.DeliveryException for temporary failures
     */
    Result send(String token, PushMessage message);

    enum Result {
        DELIVERED,
        INVALID_TOKEN
    }

    /**
     * Used when push is not configured: nothing is queued for push.
     */
    static PushSender disabled() {
        return new PushSender() {
            @Override
            public boolean isEnabled() {
                return false;
            }

            @Override
            public Result send(String token, PushMessage message) {
                throw new IllegalStateException("Push notifications are not configured");
            }
        };
    }
}
