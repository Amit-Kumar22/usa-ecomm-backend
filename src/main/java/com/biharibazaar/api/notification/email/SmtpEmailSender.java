package com.biharibazaar.api.notification.email;

import com.biharibazaar.api.notification.config.NotificationProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.util.function.Supplier;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

/**
 * Sends through the SMTP server in {@code spring.mail.*} (Mailpit locally; any provider, including the
 * Amazon SES SMTP endpoint, in production).
 */
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mailSender;
    private final NotificationProperties properties;
    private final Supplier<String> supportEmail;

    public SmtpEmailSender(JavaMailSender mailSender, NotificationProperties properties, Supplier<String> supportEmail) {
        this.mailSender = mailSender;
        this.properties = properties;
        this.supportEmail = supportEmail;
    }

    @Override
    public void send(EmailMessage message) {
        MimeMessage mime;
        try {
            mime = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, false, StandardCharsets.UTF_8.name());
            helper.setFrom(properties.mail().fromAddress(), properties.mail().fromName());
            helper.setReplyTo(supportEmail.get());
            if (message.toName() == null || message.toName().isBlank()) {
                helper.setTo(message.toAddress());
            } else {
                helper.setTo(new InternetAddress(message.toAddress(), message.toName(), StandardCharsets.UTF_8.name()));
            }
            helper.setSubject(message.subject());
            helper.setText(message.htmlBody(), true);
            for (var header : message.headers().entrySet()) {
                mime.setHeader(header.getKey(), header.getValue());
            }
        } catch (MessagingException | UnsupportedEncodingException ex) {
            throw new EmailDeliveryException("The email could not be built", true, ex);
        }
        try {
            mailSender.send(mime);
        } catch (MailParseException ex) {
            throw new EmailDeliveryException("The email was refused as invalid", true, ex);
        } catch (MailException ex) {
            throw new EmailDeliveryException("SMTP delivery failed", ex);
        }
    }
}
