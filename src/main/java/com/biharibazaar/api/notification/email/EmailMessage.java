package com.biharibazaar.api.notification.email;

/**
 * A rendered email ready for delivery.
 */
public record EmailMessage(String toAddress, String toName, String subject, String htmlBody) {
}
