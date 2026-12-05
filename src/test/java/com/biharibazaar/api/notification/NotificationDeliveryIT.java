package com.biharibazaar.api.notification;

import com.biharibazaar.api.auth.google.GoogleIdTokenVerifier;
import com.biharibazaar.api.common.outbox.OutboxDispatcher;
import com.biharibazaar.api.notification.delivery.NotificationDispatcher;
import com.biharibazaar.api.notification.email.EmailDeliveryException;
import com.biharibazaar.api.notification.email.EmailMessage;
import com.biharibazaar.api.notification.email.EmailSender;
import com.biharibazaar.api.notification.push.PushSender;
import com.biharibazaar.api.notification.service.UnsubscribeTokens;
import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.OrderFixtures;
import com.biharibazaar.api.support.TestcontainersConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The real notification module: order events become queued emails, push messages and in-app entries, sent
 * once each by the dispatcher. Only the email provider, FCM, Google and PayPal are mocked.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class NotificationDeliveryIT {

    private static final String ADMIN_EMAIL = "root@test.biharibazaar.invalid";
    private static final String ADMIN_PASSWORD = "Root!Passw0rd-Test";

    @MockitoSpyBean
    private NotificationService notificationService;
    @MockitoBean
    private EmailSender emailSender;
    @MockitoBean
    private PushSender pushSender;
    @MockitoBean
    private GoogleIdTokenVerifier googleIdTokenVerifier;
    @MockitoBean
    private PaymentGateway paymentGateway;

    @Autowired
    private TestRestTemplate restTemplate;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private OutboxDispatcher outbox;
    @Autowired
    private NotificationDispatcher dispatcher;
    @Autowired
    private UnsubscribeTokens unsubscribeTokens;

    private ApiClient api;
    private String admin;
    private CheckoutFixtures shop;
    private OrderFixtures orders;

    @BeforeEach
    void setUp() {
        reset(emailSender, pushSender);
        when(pushSender.isEnabled()).thenReturn(true);
        when(pushSender.send(anyString(), any())).thenReturn(PushSender.Result.DELIVERED);
        api = new ApiClient(restTemplate, objectMapper, notificationService);
        admin = api.login(ADMIN_EMAIL, ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
        orders = new OrderFixtures(api, shop, paymentGateway, admin);
        orders.company();
    }

    @Test
    void eachOrderEventSendsItsEmailAndPushExactlyOnce() {
        String email = ApiClient.uniqueEmail("notify");
        String token = api.registerVerified(email).accessToken();
        ApiClient.Response device = api.post("/api/v1/me/devices", Map.of("token", "fcm-token-" + email.hashCode(),
                "platform", "ANDROID", "appVersion", "1.0.0"), token);
        assertThat(device.status()).as(device.raw()).isEqualTo(201);
        assertThat(device.json().path("pushEnabled").asBoolean()).isTrue();

        OrderFixtures.Order order = orders.pay(orders.order(token, shop.item("12.99", 10)));
        outbox.dispatchDue();
        awaitSent(email, "ORDER_CONFIRMED", 2);

        // The outbox delivers at least once: the same event again queues nothing new.
        jdbc.update("UPDATE outbox_events SET published_at = NULL, next_attempt_at = UTC_TIMESTAMP(6) "
                + "WHERE aggregate_id = ?", order.id());
        outbox.dispatchDue();
        dispatcher.dispatchDue();
        assertThat(count(email, "ORDER_CONFIRMED")).isEqualTo(2);
        verify(emailSender, times(1)).send(argThat(message -> message.toAddress().equals(email)
                && message.subject().contains(order.number())));
        verify(pushSender, times(1)).send(anyString(), argThat(push -> push.title().contains(order.number())
                && push.title().contains("confirmed")));

        orders.ship(order);
        orders.track(order, "OUT_FOR_DELIVERY");
        orders.deliver(order);
        outbox.dispatchDue();
        awaitSent(email, "ORDER_SHIPPED", 2);
        awaitSent(email, "ORDER_OUT_FOR_DELIVERY", 2);
        awaitSent(email, "ORDER_DELIVERED", 2);
        EmailMessage delivered = lastEmail(email, "delivered");
        assertThat(delivered.htmlBody()).contains("#reviews");

        // The bell icon shows every step; the badge clears.
        JsonNode inbox = ok(api.get("/api/v1/me/notifications", token)).json();
        List<String> types = inbox.path("content").findValuesAsText("type");
        assertThat(types).contains("ORDER_CONFIRMED", "ORDER_SHIPPED", "ORDER_OUT_FOR_DELIVERY", "ORDER_DELIVERED", "WELCOME");
        assertThat(types.stream().filter("ORDER_CONFIRMED"::equals).count()).isEqualTo(1);
        long unread = ok(api.get("/api/v1/me/notifications/unread-count", token)).json().path("unread").asLong();
        assertThat(unread).isEqualTo(inbox.path("totalElements").asLong());
        String first = inbox.path("content").get(0).path("id").asText();
        assertThat(ok(api.post("/api/v1/me/notifications/" + first + "/read", null, token)).json().path("read").asBoolean())
                .isTrue();
        assertThat(ok(api.get("/api/v1/me/notifications/unread-count", token)).json().path("unread").asLong())
                .isEqualTo(unread - 1);
        ok(api.post("/api/v1/me/notifications/read-all", null, token));
        assertThat(ok(api.get("/api/v1/me/notifications?unreadOnly=true", token)).json().path("totalElements").asLong())
                .isZero();
        assertThat(api.post("/api/v1/me/notifications/" + first + "/read", null, shop.customer()).status()).isEqualTo(404);
    }

    @Test
    void pushRespectsPreferencesAndUnregisteredDevices() {
        String email = ApiClient.uniqueEmail("quiet");
        String token = api.registerVerified(email).accessToken();
        String pushToken = "fcm-quiet-" + email.hashCode();
        ok(api.post("/api/v1/me/devices", Map.of("token", pushToken, "platform", "ANDROID"), token));
        JsonNode preferences = ok(api.put("/api/v1/me/notification-preferences", Map.of("marketingEmails", false,
                "pushOrderUpdates", false, "pushMarketing", false, "smsOrderUpdates", false), token)).json();
        assertThat(preferences.path("orderEmails").asBoolean()).isTrue();
        assertThat(preferences.path("pushOrderUpdates").asBoolean()).isFalse();

        OrderFixtures.Order order = orders.pay(orders.order(token, shop.item("12.99", 10)));
        outbox.dispatchDue();
        awaitSent(email, "ORDER_CONFIRMED", 1);
        assertThat(jdbc.queryForObject("SELECT channel FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.email = ? AND n.template = 'ORDER_CONFIRMED'", String.class, email)).isEqualTo("EMAIL");

        assertThat(api.post("/api/v1/me/devices/unregister", Map.of("token", pushToken), token).status()).isEqualTo(204);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM device_tokens d JOIN users u ON u.id = d.user_id "
                + "WHERE u.email = ?", Integer.class, email)).isZero();
        assertThat(order.number()).isNotBlank();
    }

    @Test
    void failedEmailIsRetriedWithBackoffAndAdminsCanResendWhatFailed() {
        String flaky = ApiClient.uniqueEmail("flaky");
        doThrow(new EmailDeliveryException("connection reset", null)).doNothing()
                .when(emailSender).send(argThat(message -> message.toAddress().equals(flaky)
                        && message.subject().startsWith("Welcome")));
        api.registerVerified(flaky);

        Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> "PENDING".equals(status(flaky, "WELCOME")));
        Map<String, Object> row = row(flaky, "WELCOME");
        assertThat(row.get("attempts")).isEqualTo(1);
        assertThat((String) row.get("last_error")).contains("connection reset");
        assertThat(((java.time.LocalDateTime) row.get("next_attempt_at")).toInstant(java.time.ZoneOffset.UTC))
                .isAfter(Instant.now().plusSeconds(20));

        jdbc.update("UPDATE notifications n JOIN users u ON u.id = n.user_id SET n.next_attempt_at = UTC_TIMESTAMP(6) "
                + "WHERE u.email = ? AND n.template = 'WELCOME'", flaky);
        dispatcher.dispatchDue();
        assertThat(status(flaky, "WELCOME")).isEqualTo("SENT");
        assertThat(row(flaky, "WELCOME").get("content")).isNull();

        String rejected = ApiClient.uniqueEmail("rejected");
        doThrow(new EmailDeliveryException("mailbox does not exist", true, null))
                .when(emailSender).send(argThat(message -> message.toAddress().equals(rejected)
                        && message.subject().startsWith("Welcome")));
        api.registerVerified(rejected);
        Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> "FAILED".equals(status(rejected, "WELCOME")));

        String userId = jdbc.queryForObject("SELECT public_id FROM users WHERE email = ?", String.class, rejected);
        JsonNode failed = ok(api.get("/api/v1/admin/notifications?status=FAILED&userId=" + userId, admin)).json();
        assertThat(failed.path("totalElements").asLong()).isEqualTo(1);
        JsonNode message = failed.path("content").get(0);
        assertThat(message.path("retryable").asBoolean()).isTrue();
        assertThat(message.toString()).doesNotContain("content", "htmlBody");

        reset(emailSender);
        ApiClient.Response retried = api.post("/api/v1/admin/notifications/" + message.path("id").asText() + "/retry",
                null, admin);
        assertThat(retried.status()).as(retried.raw()).isEqualTo(200);
        Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> "SENT".equals(status(rejected, "WELCOME")));
        assertThat(api.post("/api/v1/admin/notifications/" + message.path("id").asText() + "/retry", null, admin)
                .errorCode()).isEqualTo("NOTIFICATION_NOT_RETRYABLE");
    }

    @Test
    void marketingEmailCarriesAnUnsubscribeLinkThatWorksWithoutSigningIn() {
        String email = ApiClient.uniqueEmail("promo");
        String token = api.registerVerified(email).accessToken();
        ok(api.put("/api/v1/me/notification-preferences", Map.of("marketingEmails", true, "pushOrderUpdates", true,
                "pushMarketing", false, "smsOrderUpdates", false), token));
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
        String userPublicId = jdbc.queryForObject("SELECT public_id FROM users WHERE email = ?", String.class, email);

        notificationService.sendAbandonedCart(new NotificationService.Recipient(email, "Promo", userId),
                new NotificationService.AbandonedCart("cart-" + userId, Instant.now(),
                        List.of(new NotificationService.CartLine("Thekua (500 g)", 2, "12.99 USD"))));
        awaitSent(email, "ABANDONED_CART", 1);
        EmailMessage reminder = lastEmail(email, "cart");
        String unsubscribeToken = unsubscribeTokens.issue(userPublicId);
        assertThat(reminder.headers()).containsKey("List-Unsubscribe");
        assertThat(reminder.htmlBody()).contains("/unsubscribe?token=" + unsubscribeToken, "Maa Annapurna Foods");

        assertThat(api.post("/api/v1/public/notifications/unsubscribe", Map.of("token", userPublicId + ".bad"), null)
                .errorCode()).isEqualTo("INVALID_UNSUBSCRIBE_TOKEN");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        ResponseEntity<String> oneClick = restTemplate.exchange(
                "/api/v1/public/notifications/unsubscribe/one-click?token=" + unsubscribeToken, HttpMethod.POST,
                new HttpEntity<>("List-Unsubscribe=One-Click", headers), String.class);
        assertThat(oneClick.getStatusCode().value()).isEqualTo(200);
        assertThat(ok(api.post("/api/v1/public/notifications/unsubscribe", Map.of("token", unsubscribeToken), null))
                .status()).isEqualTo(200);
        assertThat(ok(api.get("/api/v1/me/notification-preferences", token)).json().path("marketingEmails").asBoolean())
                .isFalse();

        // Without consent the next reminder is not sent at all.
        notificationService.sendAbandonedCart(new NotificationService.Recipient(email, "Promo", userId),
                new NotificationService.AbandonedCart("cart-" + userId, Instant.now().plusSeconds(60),
                        List.of(new NotificationService.CartLine("Thekua (500 g)", 1, "12.99 USD"))));
        assertThat(count(email, "ABANDONED_CART")).isEqualTo(1);
    }

    // ---------------------------------------------------------------- helpers

    private void awaitSent(String email, String template, int expected) {
        Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            dispatcher.dispatchDue();
            assertThat(jdbc.queryForList("SELECT n.status FROM notifications n JOIN users u ON u.id = n.user_id "
                    + "WHERE u.email = ? AND n.template = ?", String.class, email, template))
                    .hasSize(expected).containsOnly("SENT");
        });
    }

    private int count(String email, String template) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.email = ? AND n.template = ?", Integer.class, email, template);
    }

    private String status(String email, String template) {
        List<String> statuses = jdbc.queryForList("SELECT n.status FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.email = ? AND n.template = ? AND n.channel = 'EMAIL'", String.class, email, template);
        return statuses.isEmpty() ? null : statuses.get(0);
    }

    private Map<String, Object> row(String email, String template) {
        return jdbc.queryForMap("SELECT n.* FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.email = ? AND n.template = ? AND n.channel = 'EMAIL'", email, template);
    }

    private EmailMessage lastEmail(String email, String subjectPart) {
        org.mockito.ArgumentCaptor<EmailMessage> captor = org.mockito.ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender, org.mockito.Mockito.atLeastOnce()).send(captor.capture());
        return captor.getAllValues().stream()
                .filter(message -> message.toAddress().equals(email) && message.subject().toLowerCase().contains(subjectPart))
                .reduce((a, b) -> b).orElseThrow();
    }

    private static ApiClient.Response ok(ApiClient.Response response) {
        assertThat(response.status()).as(response.raw()).isIn(200, 201, 204);
        return response;
    }
}
