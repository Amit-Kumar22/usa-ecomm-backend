package com.biharibazaar.api.notification.delivery;

import com.biharibazaar.api.notification.domain.NotificationChannel;
import com.biharibazaar.api.notification.domain.NotificationTemplate;

/**
 * A claimed message with its content decrypted. Lives only while it is being sent.
 *
 * @param content the channel's JSON, see {@link MessageContent}
 */
public record OutgoingMessage(Long id, String publicId, NotificationChannel channel, NotificationTemplate template,
                              Long userId, String recipient, String subject, String content) {
}
