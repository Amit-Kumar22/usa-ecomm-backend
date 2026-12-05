package com.biharibazaar.api.notification.sms;

/**
 * Sends text messages. Optional: without credentials nothing is queued for SMS.
 */
public interface SmsSender {

    boolean isEnabled();

    /**
     * @param phoneNumber E.164, e.g. +12015550123
     * @throws com.biharibazaar.api.notification.delivery.DeliveryException when it could not be sent
     */
    void send(String phoneNumber, String text);

    static SmsSender disabled() {
        return new SmsSender() {
            @Override
            public boolean isEnabled() {
                return false;
            }

            @Override
            public void send(String phoneNumber, String text) {
                throw new IllegalStateException("SMS is not configured");
            }
        };
    }
}
