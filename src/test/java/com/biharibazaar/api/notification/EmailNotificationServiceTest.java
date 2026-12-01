package com.biharibazaar.api.notification;

import com.biharibazaar.api.notification.config.NotificationProperties;
import com.biharibazaar.api.notification.email.EmailMessage;
import com.biharibazaar.api.notification.email.EmailNotificationService;
import com.biharibazaar.api.notification.email.EmailSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class EmailNotificationServiceTest {

    private final EmailSender emailSender = mock(EmailSender.class);
    private EmailNotificationService service;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        NotificationProperties properties = new NotificationProperties("Bihari Bazaar",
                new NotificationProperties.Mail("no-reply@example.com", "Bihari Bazaar"), "support@example.com",
                "https://shop.example.com", "https://admin.example.com", "/reset-password", "/accept-invite");
        service = new EmailNotificationService(engine, emailSender, properties,
                Clock.fixed(Instant.parse("2026-11-28T00:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void verificationEmailContainsCodeAndLayout() {
        service.sendEmailVerificationCode(new NotificationService.Recipient("asha@example.com", "Asha"), "482913",
                Duration.ofMinutes(10));

        EmailMessage message = captured();
        assertThat(message.toAddress()).isEqualTo("asha@example.com");
        assertThat(message.subject()).isEqualTo("Your Bihari Bazaar verification code");
        assertThat(message.htmlBody())
                .contains("482913", "Hi <span>Asha</span>", "10", "support@example.com", "2026")
                .startsWith("<!DOCTYPE html>");
    }

    @Test
    void passwordResetLinkPointsAtStorefront() {
        service.sendPasswordReset(new NotificationService.Recipient("asha@example.com", "Asha"), "tok_abc-123",
                Duration.ofMinutes(30));

        assertThat(captured().htmlBody()).contains("https://shop.example.com/reset-password?token=tok_abc-123");
    }

    @Test
    void staffInvitationLinkPointsAtAdminConsole() {
        service.sendStaffInvitation(new NotificationService.Recipient("ravi@example.com", "Ravi"), "inv",
                Duration.ofHours(72));

        assertThat(captured().htmlBody()).contains("https://admin.example.com/accept-invite?token=inv", "72");
    }

    @Test
    void namesAreHtmlEscaped() {
        service.sendWelcome(new NotificationService.Recipient("x@example.com", "<b>Eve</b>"));

        assertThat(captured().htmlBody()).contains("&lt;b&gt;Eve&lt;/b&gt;").doesNotContain("<b>Eve</b>");
    }

    @Test
    void deliveryFailureIsSwallowed() {
        doThrow(new IllegalStateException("smtp down")).when(emailSender).send(any());

        service.sendPasswordChanged(new NotificationService.Recipient("x@example.com", "X"));

        verify(emailSender).send(any());
    }

    @Test
    void orderEmailsShowTheirDetailsAndEscapeHtml() {
        NotificationService.Recipient asha = new NotificationService.Recipient("asha@example.com", "Asha");
        service.sendOrderConfirmation(asha, new OrderEmail("ORD-2026-000001",
                List.of(new OrderEmail.Item("<b>Thekua</b> (500 g)", 2, "25.98 USD")),
                List.of(new OrderEmail.Amount("Shipping", "35.50 USD")), "73.15 USD",
                List.of("Asha Kumari", "Edison, NJ 08817"), "7–12 business days"));
        service.sendRefundIssued(asha, "ORD-2026-000001", "10.00 USD");
        service.sendOrderReviewAlert(asha, "ORD-2026-000001", "Different amount");

        ArgumentCaptor<EmailMessage> messages = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender, org.mockito.Mockito.times(3)).send(messages.capture());
        assertThat(messages.getAllValues().get(0).htmlBody()).contains("ORD-2026-000001", "&lt;b&gt;Thekua", "x 2",
                "35.50 USD", "73.15 USD", "Edison, NJ 08817", "business days");
        assertThat(messages.getAllValues().get(1).htmlBody()).contains("10.00 USD", "ORD-2026-000001");
        assertThat(messages.getAllValues().get(2).htmlBody()).contains("Different amount", "https://admin.example.com");
    }

    @Test
    void orderStatusEmailsShowTrackingAndRefunds() {
        NotificationService.Recipient asha = new NotificationService.Recipient("asha@example.com", "Asha");
        service.sendOrderShipped(asha, "ORD-2026-000001", "DHL Express", "1234567890", "https://track.example.com/1");
        service.sendOrderShipped(asha, "ORD-2026-000001", "DHL Express", "1234567890", null);
        service.sendOrderDelivered(asha, "ORD-2026-000001");
        service.sendOrderCancelled(asha, "ORD-2026-000001", true);
        service.sendOrderCancelled(asha, "ORD-2026-000001", false);

        ArgumentCaptor<EmailMessage> messages = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender, org.mockito.Mockito.times(5)).send(messages.capture());
        List<String> bodies = messages.getAllValues().stream().map(EmailMessage::htmlBody).toList();
        assertThat(bodies).allSatisfy(body -> assertThat(body).contains("ORD-2026-000001"));
        assertThat(bodies.get(0)).contains("DHL Express", "1234567890", "https://track.example.com/1");
        assertThat(bodies.get(1)).contains("1234567890").doesNotContain("Track your parcel");
        assertThat(bodies.get(2)).contains("delivered");
        assertThat(bodies.get(3)).contains("started your refund");
        assertThat(bodies.get(4)).doesNotContain("refund");
    }

    private EmailMessage captured() {
        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender).send(captor.capture());
        return captor.getValue();
    }
}
