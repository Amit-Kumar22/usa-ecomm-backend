package com.biharibazaar.api.subscription;

import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.OrderFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;

class SubscriptionIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private String admin;
    private CheckoutFixtures shop;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
        new OrderFixtures(api, shop, paymentGateway, admin).company();
    }

    @AfterEach
    void switchOff() {
        api.put("/api/v1/admin/subscriptions/settings", settings(false), admin);
    }

    @Test
    void aSubscriberGetsTheBoxInTheCartWithAPersonalCoupon() {
        CheckoutFixtures.Item item = shop.item("12.99", 30);
        ApiClient.Response plan = api.post("/api/v1/admin/subscriptions/plans", Map.of("name", CatalogFixtures.unique("Snack box "),
                "intervalDays", 30, "discountPercent", "10", "active", true,
                "items", List.of(Map.of("variantId", item.variantId(), "quantity", 2))), admin);
        assertThat(plan.status()).as(plan.raw()).isEqualTo(201);
        String planId = plan.json().path("planId").asText();
        assertThat(plan.json().path("itemsPrice").path("amount").asText()).isEqualTo("25.98");
        assertThat(plan.json().path("boxPrice").path("amount").asText()).isEqualTo("23.38");

        String buyer = shop.customer();
        assertThat(api.get("/api/v1/public/subscription-plans", null).json()).isEmpty();
        assertThat(api.post("/api/v1/me/subscriptions", Map.of("planId", planId), buyer).status()).isEqualTo(422);
        assertThat(api.put("/api/v1/admin/subscriptions/settings", settings(true), admin).status()).isEqualTo(200);
        assertThat(api.get("/api/v1/public/subscription-plans", null).raw()).contains(planId);

        ApiClient.Response subscribed = api.post("/api/v1/me/subscriptions", Map.of("planId", planId), buyer);
        assertThat(subscribed.status()).as(subscribed.raw()).isEqualTo(201);
        String subscriptionId = subscribed.json().path("subscriptionId").asText();
        LocalDate today = LocalDate.now(ZoneId.of("America/New_York"));
        assertThat(subscribed.json().path("nextBoxOn").asText()).isEqualTo(today.toString());

        clearInvocations(notificationService);
        assertThat(api.post("/api/v1/admin/subscriptions/run", null, admin).json().path("boxesPrepared").asInt())
                .isGreaterThanOrEqualTo(1);
        ArgumentCaptor<NotificationService.SubscriptionBoxReady> box =
                ArgumentCaptor.forClass(NotificationService.SubscriptionBoxReady.class);
        verify(notificationService, org.mockito.Mockito.atLeastOnce()).sendSubscriptionBox(any(), box.capture());
        String code = box.getAllValues().stream().filter(b -> b.items().size() == 1).map(
                NotificationService.SubscriptionBoxReady::couponCode).filter(c -> c != null && c.startsWith("BOX-"))
                .reduce((a, b) -> b).orElseThrow();
        assertThat(api.get("/api/v1/cart", buyer).json().path("items").get(0).path("quantity").asInt()).isEqualTo(2);

        JsonNode mine = api.get("/api/v1/me/subscriptions", buyer).json().get(0);
        assertThat(mine.path("boxes").asInt()).isEqualTo(1);
        assertThat(mine.path("nextBoxOn").asText()).isEqualTo(today.plusDays(30).toString());
        assertThat(mine.path("recentBoxes").get(0).path("couponCode").asText()).isEqualTo(code);

        String other = shop.customer();
        shop.add(other, item, 1);
        assertThat(preview(other, code).raw()).contains("not available for your account");
        ApiClient.Response own = preview(buyer, code);
        assertThat(own.status()).as(own.raw()).isEqualTo(200);
        assertThat(own.json().path("pricing").path("couponDiscount").path("amount").asText()).isEqualTo("2.60");
        Map<String, Object> order = new HashMap<>(Map.of("addressId", address(buyer), "serviceLevel", "STANDARD",
                "couponCode", code, "expectedTotal", own.json().path("pricing").path("total").path("amount").asText()));
        ApiClient.Response placed = api.exchange(HttpMethod.POST, "/api/v1/orders", order, buyer,
                Map.of("Idempotency-Key", UUID.randomUUID().toString()));
        assertThat(placed.status()).as(placed.raw()).isEqualTo(201);
        assertThat(api.get("/api/v1/me/subscriptions", buyer).json().get(0).path("recentBoxes").get(0)
                .path("orderNumber").asText()).isEqualTo(placed.json().path("orderNumber").asText());

        String base = "/api/v1/me/subscriptions/" + subscriptionId;
        assertThat(api.post(base + "/skip", null, buyer).json().path("nextBoxOn").asText())
                .isEqualTo(today.plusDays(60).toString());
        assertThat(api.post(base + "/pause", null, buyer).json().path("status").asText()).isEqualTo("PAUSED");
        assertThat(api.post(base + "/resume", null, buyer).json().path("status").asText()).isEqualTo("ACTIVE");
        assertThat(api.post(base + "/cancel", null, buyer).json().path("status").asText()).isEqualTo("CANCELLED");
        assertThat(api.post(base + "/resume", null, buyer).status()).isEqualTo(409);
        assertThat(api.post(base + "/cancel", null, other).status()).isEqualTo(404);
        assertThat(api.get("/api/v1/admin/subscriptions?status=CANCELLED", admin).raw()).contains(subscriptionId);
    }

    private final Map<String, String> addresses = new HashMap<>();

    private String address(String token) {
        return addresses.computeIfAbsent(token, t -> shop.address(t, "NJ", "08817"));
    }

    private ApiClient.Response preview(String token, String code) {
        Map<String, Object> body = new HashMap<>(Map.of("addressId", address(token), "serviceLevel", "STANDARD"));
        body.put("couponCode", code);
        return api.post("/api/v1/checkout/preview", body, token);
    }

    private static Map<String, Object> settings(boolean on) {
        return Map.of("enabled", on, "payWithinDays", 7, "maxActivePerCustomer", 3);
    }
}
