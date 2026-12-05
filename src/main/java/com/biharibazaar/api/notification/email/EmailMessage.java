package com.biharibazaar.api.notification.email;

import java.util.Map;

/**
 * A rendered email ready for delivery.
 *
 * @param headers extra headers such as {@code List-Unsubscribe}; empty for most messages
 */
public record EmailMessage(String toAddress, String toName, String subject, String htmlBody, Map<String, String> headers) {

    public EmailMessage {
        headers = headers == null ? Map.of() : Map.copyOf(headers);
    }

    public EmailMessage(String toAddress, String toName, String subject, String htmlBody) {
        this(toAddress, toName, subject, htmlBody, Map.of());
    }
}
