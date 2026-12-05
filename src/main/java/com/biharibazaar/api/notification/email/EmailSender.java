package com.biharibazaar.api.notification.email;

/**
 * Transport for rendered emails: SMTP, or the Amazon SES API (MAIL_PROVIDER).
 */
public interface EmailSender {

    /**
     * @throws EmailDeliveryException when the message could not be handed to the transport
     */
    void send(EmailMessage message);
}
