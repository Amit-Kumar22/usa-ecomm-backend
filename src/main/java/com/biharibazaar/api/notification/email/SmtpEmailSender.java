package com.biharibazaar.api.notification.email;

import com.biharibazaar.api.notification.config.NotificationProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mailSender;
    private final NotificationProperties properties;

    @Override
    public void send(EmailMessage message) {
        try {
            MimeMessage mime = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, false, StandardCharsets.UTF_8.name());
            helper.setFrom(properties.mail().fromAddress(), properties.mail().fromName());
            helper.setReplyTo(properties.supportEmail());
            if (message.toName() == null || message.toName().isBlank()) {
                helper.setTo(message.toAddress());
            } else {
                helper.setTo(new jakarta.mail.internet.InternetAddress(message.toAddress(), message.toName(),
                        StandardCharsets.UTF_8.name()));
            }
            helper.setSubject(message.subject());
            helper.setText(message.htmlBody(), true);
            mailSender.send(mime);
        } catch (MessagingException | UnsupportedEncodingException | MailException ex) {
            throw new EmailDeliveryException("SMTP delivery failed", ex);
        }
    }
}
