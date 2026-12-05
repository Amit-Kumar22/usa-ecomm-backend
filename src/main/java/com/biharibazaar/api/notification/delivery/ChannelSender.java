package com.biharibazaar.api.notification.delivery;

import com.biharibazaar.api.notification.domain.NotificationChannel;

/**
 * Delivers one channel. Runs outside any transaction.
 */
public interface ChannelSender {

    NotificationChannel channel();

    /**
     * @throws DeliveryException when the message could not be delivered
     */
    DeliveryOutcome send(OutgoingMessage message);
}
