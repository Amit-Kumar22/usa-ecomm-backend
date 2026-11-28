package com.biharibazaar.api.notification.email;

/**
 * Transport for rendered emails (SMTP today; a provider API such as SES or SendGrid can replace it).
 */
public interface EmailSender {

    /**
     * @throws EmailDeliveryException when the message could not be handed to the transport
     */
    void send(EmailMessage message);
}
