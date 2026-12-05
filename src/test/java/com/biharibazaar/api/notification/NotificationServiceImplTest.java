package com.biharibazaar.api.notification;

import com.biharibazaar.api.notification.NotificationService.Recipient;
import com.biharibazaar.api.notification.config.NotificationProperties;
import com.biharibazaar.api.notification.domain.InAppReference;
import com.biharibazaar.api.notification.domain.NotificationTemplate;
import com.biharibazaar.api.notification.service.EmailRenderer;
import com.biharibazaar.api.notification.service.Message;
import com.biharibazaar.api.notification.service.NotificationLinks;
import com.biharibazaar.api.notification.service.NotificationQueue;
import com.biharibazaar.api.notification.service.NotificationServiceImpl;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-28T00:00:00Z");
    private static final Recipient ASHA = new Recipient("asha@example.com", "Asha", 7L);
    private static final NotificationService.OrderRef ORDER =
            new NotificationService.OrderRef("0d6c5b8e-1111-4c1b-9d55-1a2b3c4d5e6f", "ORD-2026-000001");

    private final NotificationQueue queue = mock(NotificationQueue.class);
    private NotificationServiceImpl service;
    private EmailRenderer renderer;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        NotificationProperties properties = NotificationTestProperties.create("https://api.example.com");
        NotificationLinks links = new NotificationLinks(properties);
        StoreSettingsProvider storeSettings = mock(StoreSettingsProvider.class);
        when(storeSettings.current()).thenReturn(new StoreSettingsProvider.Effective(false, null, null, null,
                "support@example.com", null, null));
        renderer = new EmailRenderer(engine, properties, Clock.fixed(NOW, ZoneOffset.UTC), storeSettings);
        service = new NotificationServiceImpl(queue, links, properties);
    }

    @Test
    void verificationEmailContainsCodeAndLayoutAndIsNotDeduplicated() {
        service.sendEmailVerificationCode(ASHA, "482913", Duration.ofMinutes(10));

        Message message = captured();
        assertThat(message.dedupKey()).isNull();
        assertThat(message.inApp()).isNull();
        assertThat(message.email().subject()).isEqualTo("Your Bihari Bazaar verification code");
        assertThat(html(message, null)).contains("482913", "Hi <span>Asha</span>", "10", "support@example.com", "2026")
                .startsWith("<!DOCTYPE html>");
    }

    @Test
    void accountLinksPointAtTheRightApps() {
        service.sendPasswordReset(ASHA, "tok_abc-123", Duration.ofMinutes(30));
        assertThat(html(captured(), null)).contains("https://shop.example.com/reset-password?token=tok_abc-123");

        NotificationQueue other = mock(NotificationQueue.class);
        NotificationProperties properties = NotificationTestProperties.create(null);
        new NotificationServiceImpl(other, new NotificationLinks(properties), properties)
                .sendStaffInvitation(new Recipient("ravi@example.com", "Ravi"), "inv", Duration.ofHours(72));
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(other).enqueue(any(), captor.capture());
        assertThat(html(captor.getValue(), null)).contains("https://admin.example.com/accept-invite?token=inv", "72");
    }

    @Test
    void namesAreHtmlEscaped() {
        Recipient eve = new Recipient("x@example.com", "<b>Eve</b>", 9L);
        service.sendWelcome(eve);

        Message message = captured();
        assertThat(message.dedupKey()).isEqualTo("WELCOME:9");
        assertThat(renderer.render(eve, message.email(), null)).contains("&lt;b&gt;Eve&lt;/b&gt;").doesNotContain("<b>Eve</b>");
    }

    @Test
    void orderConfirmationGoesToEveryChannelOnceAndEscapesHtml() {
        service.sendOrderConfirmation(ASHA, new OrderEmail(ORDER.orderId(), ORDER.orderNumber(),
                List.of(new OrderEmail.Item("<b>Thekua</b> (500 g)", 2, "25.98 USD")),
                List.of(new OrderEmail.Amount("Shipping", "35.50 USD")), "73.15 USD",
                List.of("Asha Kumari", "Edison, NJ 08817"), "7–12 business days"));

        Message message = captured();
        assertThat(message.template()).isEqualTo(NotificationTemplate.ORDER_CONFIRMED);
        assertThat(message.dedupKey()).isEqualTo("ORDER_CONFIRMED:" + ORDER.orderId());
        assertThat(message.push().data()).containsEntry("orderId", ORDER.orderId());
        assertThat(message.inApp().referenceType()).isEqualTo(InAppReference.ORDER);
        assertThat(message.inApp().link()).isEqualTo("/account/orders/" + ORDER.orderId());
        assertThat(html(message, null)).contains("ORD-2026-000001", "&lt;b&gt;Thekua", "x 2", "35.50 USD", "73.15 USD",
                "Edison, NJ 08817", "business days", "https://shop.example.com/account/orders/" + ORDER.orderId());
    }

    @Test
    void shippingMessagesShowTrackingAndHaveOneKeyPerShipment() {
        service.sendOrderShipped(ASHA, ORDER, new NotificationService.Parcel("s-1", "DHL Express", "1234567890",
                "https://track.example.com/1"));
        Message shipped = captured();
        assertThat(shipped.dedupKey()).isEqualTo("ORDER_SHIPPED:s-1");
        assertThat(shipped.sms().text()).contains("ORD-2026-000001", "1234567890");
        assertThat(html(shipped, null)).contains("DHL Express", "1234567890", "https://track.example.com/1");

        NotificationQueue other = mock(NotificationQueue.class);
        NotificationProperties properties = NotificationTestProperties.create(null);
        new NotificationServiceImpl(other, new NotificationLinks(properties), properties).sendOrderShipped(ASHA, ORDER,
                new NotificationService.Parcel("s-1", "DHL Express", "1234567890", null));
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(other).enqueue(any(), captor.capture());
        assertThat(html(captor.getValue(), null)).contains("1234567890").doesNotContain("Track your parcel");
    }

    @Test
    void deliveredEmailAsksForAReviewOfEachProduct() {
        service.sendOrderDelivered(ASHA, ORDER, "s-1",
                List.of(new NotificationService.ReviewableProduct("p-1", "thekua", "Thekua")));

        Message message = captured();
        assertThat(message.dedupKey()).isEqualTo("ORDER_DELIVERED:s-1");
        assertThat(html(message, null)).contains("delivered", "Thekua", "https://shop.example.com/products/thekua#reviews");
    }

    @Test
    void cancelledEmailMentionsTheRefundOnlyWhenOneStarted() {
        service.sendOrderCancelled(ASHA, ORDER, true);
        assertThat(html(captured(), null)).contains("ORD-2026-000001", "started your refund");

        NotificationQueue other = mock(NotificationQueue.class);
        NotificationProperties properties = NotificationTestProperties.create(null);
        new NotificationServiceImpl(other, new NotificationLinks(properties), properties)
                .sendOrderCancelled(ASHA, ORDER, false);
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(other).enqueue(any(), captor.capture());
        assertThat(html(captor.getValue(), null)).doesNotContain("refund");
    }

    @Test
    void paymentFailedShowsTheDeadlineInUsTime() {
        service.sendPaymentFailed(ASHA, ORDER, "pay-1", Instant.parse("2026-11-28T15:15:00Z"));

        Message message = captured();
        assertThat(message.dedupKey()).isEqualTo("PAYMENT_FAILED:pay-1");
        assertThat(html(message, null)).contains("Nov 28, 10:15 AM EST", "https://shop.example.com/account/orders/"
                + ORDER.orderId());
    }

    @Test
    void refundAndIssueUpdatesHaveTheirOwnKeys() {
        service.sendRefundIssued(ASHA, ORDER, "r-1", "10.00 USD");
        Message refund = captured();
        assertThat(refund.dedupKey()).isEqualTo("REFUND_ISSUED:r-1");
        assertThat(html(refund, null)).contains("10.00 USD", "ORD-2026-000001");

        NotificationQueue other = mock(NotificationQueue.class);
        NotificationProperties properties = NotificationTestProperties.create(null);
        new NotificationServiceImpl(other, new NotificationLinks(properties), properties).sendIssueUpdate(ASHA, ORDER,
                new NotificationService.IssueUpdate("i-1", "RESOLVED", "Refund of 5.00 USD"));
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(other).enqueue(any(), captor.capture());
        assertThat(captor.getValue().dedupKey()).isEqualTo("ISSUE_UPDATE:i-1:RESOLVED");
        assertThat(html(captor.getValue(), null)).contains("Refund of 5.00 USD");
    }

    @Test
    void abandonedCartIsMarketingWithAnUnsubscribeFooter() {
        Instant activity = Instant.parse("2026-11-27T10:00:00Z");
        service.sendAbandonedCart(ASHA, new NotificationService.AbandonedCart("c-1", activity,
                List.of(new NotificationService.CartLine("Thekua (500 g)", 2, "12.99 USD"))));

        Message message = captured();
        assertThat(message.template().getCategory()).isEqualTo(
                com.biharibazaar.api.notification.domain.NotificationCategory.MARKETING);
        assertThat(message.dedupKey()).isEqualTo("ABANDONED_CART:c-1:" + activity.toEpochMilli());
        String html = html(message, new EmailRenderer.Footer("https://shop.example.com/unsubscribe?token=t",
                "https://shop.example.com/account/notifications", List.of("Bihari Bazaar LLC", "Edison, NJ 08817")));
        assertThat(html).contains("Thekua (500 g)", "12.99 USD", "https://shop.example.com/cart",
                "https://shop.example.com/unsubscribe?token=t", "Bihari Bazaar LLC", "Edison, NJ 08817");
    }

    @Test
    void transactionalEmailsHaveNoUnsubscribeFooter() {
        service.sendRefundIssued(ASHA, ORDER, "r-1", "10.00 USD");

        assertThat(html(captured(), null)).doesNotContain("Unsubscribe");
    }

    @Test
    void backInStockAndReviewModerationLinkToTheProduct() {
        Instant now = Instant.parse("2026-11-28T00:00:00Z");
        service.sendBackInStock(ASHA, new NotificationService.BackInStock("a-1", now, "p-1", "thekua", "Thekua", "500 g"));
        Message back = captured();
        assertThat(back.dedupKey()).isEqualTo("BACK_IN_STOCK:a-1:" + now.toEpochMilli());
        assertThat(html(back, null)).contains("Thekua", "https://shop.example.com/products/thekua");

        NotificationQueue other = mock(NotificationQueue.class);
        NotificationProperties properties = NotificationTestProperties.create(null);
        new NotificationServiceImpl(other, new NotificationLinks(properties), properties).sendReviewModerated(ASHA,
                new NotificationService.ReviewModeration("rv-1", "p-1", "thekua", "Thekua", false, "No phone numbers.", now));
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(other).enqueue(eq(ASHA), captor.capture());
        assertThat(captor.getValue().template()).isEqualTo(NotificationTemplate.REVIEW_REJECTED);
        assertThat(captor.getValue().email()).isNull();
        assertThat(captor.getValue().inApp().body()).contains("No phone numbers.");
    }

    private Message captured() {
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(queue, org.mockito.Mockito.atLeastOnce()).enqueue(any(), captor.capture());
        return captor.getValue();
    }

    private String html(Message message, EmailRenderer.Footer footer) {
        return renderer.render(ASHA, message.email(), footer);
    }
}
