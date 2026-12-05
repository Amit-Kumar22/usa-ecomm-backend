package com.biharibazaar.api.notification.email;

import com.biharibazaar.api.notification.config.NotificationProperties;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.AccountSuspendedException;
import software.amazon.awssdk.services.sesv2.model.BadRequestException;
import software.amazon.awssdk.services.sesv2.model.Body;
import software.amazon.awssdk.services.sesv2.model.Content;
import software.amazon.awssdk.services.sesv2.model.Destination;
import software.amazon.awssdk.services.sesv2.model.EmailContent;
import software.amazon.awssdk.services.sesv2.model.Message;
import software.amazon.awssdk.services.sesv2.model.MessageHeader;
import software.amazon.awssdk.services.sesv2.model.MessageRejectedException;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;

import java.util.function.Supplier;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Sends through the Amazon SES v2 API. The sender address or its domain must be verified in SES, and a
 * new SES account can only send to verified addresses until AWS lifts its sandbox.
 */
public class SesEmailSender implements EmailSender {

    private final SesV2Client client;
    private final NotificationProperties properties;
    private final Supplier<String> supportEmail;

    public SesEmailSender(SesV2Client client, NotificationProperties properties, Supplier<String> supportEmail) {
        this.client = client;
        this.properties = properties;
        this.supportEmail = supportEmail;
    }

    @Override
    public void send(EmailMessage message) {
        SendEmailRequest request = SendEmailRequest.builder()
                .fromEmailAddress(address(properties.mail().fromName(), properties.mail().fromAddress()))
                .replyToAddresses(supportEmail.get())
                .destination(Destination.builder().toAddresses(recipient(message)).build())
                .content(EmailContent.builder().simple(Message.builder()
                        .subject(text(message.subject()))
                        .body(Body.builder().html(text(message.htmlBody())).build())
                        .headers(message.headers().entrySet().stream()
                                .map(header -> MessageHeader.builder().name(header.getKey()).value(header.getValue()).build())
                                .toList())
                        .build()).build())
                .build();
        try {
            client.sendEmail(request);
        } catch (MessageRejectedException | BadRequestException ex) {
            throw new EmailDeliveryException("SES refused the email: " + ex.awsErrorDetails().errorCode(), true, ex);
        } catch (AccountSuspendedException ex) {
            throw new EmailDeliveryException("The SES account is suspended", ex);
        } catch (SdkException ex) {
            throw new EmailDeliveryException("SES delivery failed", ex);
        }
    }

    private static String recipient(EmailMessage message) {
        return message.toName() == null || message.toName().isBlank() ? message.toAddress()
                : address(message.toName(), message.toAddress());
    }

    /**
     * RFC 2047 encodes the display name, so names with accents or quotes cannot break the header.
     */
    private static String address(String name, String email) {
        String encoded = Base64.getEncoder().encodeToString(name.getBytes(StandardCharsets.UTF_8));
        return "=?UTF-8?B?" + encoded + "?= <" + email + ">";
    }

    private static Content text(String value) {
        return Content.builder().data(value).charset(StandardCharsets.UTF_8.name()).build();
    }
}
