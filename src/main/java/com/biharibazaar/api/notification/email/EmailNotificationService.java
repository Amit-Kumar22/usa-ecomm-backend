package com.biharibazaar.api.notification.email;

import com.biharibazaar.api.config.AsyncConfig;
import com.biharibazaar.api.notification.InventoryAlert;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.notification.OrderEmail;
import com.biharibazaar.api.notification.config.NotificationProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import java.time.Clock;
import java.time.Duration;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Renders Thymeleaf templates from {@code templates/email/} and hands them to the {@link EmailSender}
 * on the bounded notification executor.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailNotificationService implements NotificationService {

    private final ITemplateEngine templateEngine;
    private final EmailSender emailSender;
    private final NotificationProperties properties;
    private final Clock clock;

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @Override
    public void sendEmailVerificationCode(Recipient recipient, String code, Duration validity) {
        deliver(recipient, "Your " + properties.brandName() + " verification code", "email/email-verification",
                Map.of("code", code, "validityMinutes", validity.toMinutes()));
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @Override
    public void sendWelcome(Recipient recipient) {
        deliver(recipient, "Welcome to " + properties.brandName(), "email/welcome",
                Map.of("shopUrl", properties.storefrontUrl()));
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @Override
    public void sendPasswordReset(Recipient recipient, String resetToken, Duration validity) {
        String link = link(properties.storefrontUrl(), properties.resetPasswordPath(), resetToken);
        deliver(recipient, "Reset your " + properties.brandName() + " password", "email/password-reset",
                Map.of("resetLink", link, "validityMinutes", validity.toMinutes()));
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @Override
    public void sendStaffInvitation(Recipient recipient, String inviteToken, Duration validity) {
        String link = link(properties.adminConsoleUrl(), properties.staffInvitePath(), inviteToken);
        deliver(recipient, "You have been invited to " + properties.brandName(), "email/staff-invitation",
                Map.of("inviteLink", link, "validityHours", validity.toHours()));
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @Override
    public void sendPasswordChanged(Recipient recipient) {
        deliver(recipient, "Your " + properties.brandName() + " password was changed", "email/password-changed",
                Map.of());
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @Override
    public void sendInventoryAlert(Recipient recipient, InventoryAlert alert) {
        deliver(recipient, properties.brandName() + " inventory alert: " + alert.lowStock().size() + " low stock, "
                        + alert.nearExpiry().size() + " near expiry", "email/inventory-alert",
                Map.of("alert", alert, "adminUrl", properties.adminConsoleUrl()));
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @Override
    public void sendOrderConfirmation(Recipient recipient, OrderEmail order) {
        deliver(recipient, "Your " + properties.brandName() + " order " + order.orderNumber(), "email/order-confirmation",
                Map.of("order", order));
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @Override
    public void sendOrderShipped(Recipient recipient, String orderNumber, String carrier, String trackingNumber,
                                 String trackingUrl) {
        Map<String, Object> variables = new HashMap<>(Map.of("orderNumber", orderNumber, "carrier", carrier,
                "trackingNumber", trackingNumber));
        variables.put("trackingUrl", trackingUrl);
        deliver(recipient, "Order " + orderNumber + " is on its way", "email/order-shipped", variables);
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @Override
    public void sendOrderDelivered(Recipient recipient, String orderNumber) {
        deliver(recipient, "Order " + orderNumber + " was delivered", "email/order-delivered",
                Map.of("orderNumber", orderNumber));
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @Override
    public void sendOrderCancelled(Recipient recipient, String orderNumber, boolean refundStarted) {
        deliver(recipient, "Order " + orderNumber + " was cancelled", "email/order-cancelled",
                Map.of("orderNumber", orderNumber, "refundStarted", refundStarted));
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @Override
    public void sendRefundIssued(Recipient recipient, String orderNumber, String amount) {
        deliver(recipient, "Refund for order " + orderNumber, "email/refund-issued",
                Map.of("orderNumber", orderNumber, "amount", amount));
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @Override
    public void sendOrderReviewAlert(Recipient recipient, String orderNumber, String reason) {
        deliver(recipient, "Action needed: order " + orderNumber, "email/order-review",
                Map.of("orderNumber", orderNumber, "reason", reason, "adminUrl", properties.adminConsoleUrl()));
    }

    private void deliver(Recipient recipient, String subject, String template, Map<String, Object> variables) {
        try {
            Context context = new Context(Locale.US);
            context.setVariable("brandName", properties.brandName());
            context.setVariable("supportEmail", properties.supportEmail());
            context.setVariable("name", recipient.name());
            context.setVariable("year", Year.now(clock.withZone(ZoneOffset.UTC)).getValue());
            context.setVariables(variables);
            String html = templateEngine.process(template, context);
            emailSender.send(new EmailMessage(recipient.email(), recipient.name(), subject, html));
            log.info("Email '{}' sent", template);
        } catch (RuntimeException ex) {
            log.error("Email '{}' could not be delivered", template, ex);
        }
    }

    private static String link(String baseUrl, String path, String token) {
        return UriComponentsBuilder.fromUriString(baseUrl)
                .path(path)
                .queryParam("token", token)
                .build()
                .toUriString();
    }
}
