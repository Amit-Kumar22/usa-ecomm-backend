package com.biharibazaar.api.rewards;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.outbox.OutboxDispatcher;
import com.biharibazaar.api.order.service.OrderExpiryService;
import com.biharibazaar.api.rewards.service.RewardsJobs;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.OrderFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RewardsIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private OutboxDispatcher outbox;
    @Autowired
    private OrderExpiryService expiryService;
    @Autowired
    private RewardsJobs rewardsJobs;

    private String admin;
    private CheckoutFixtures shop;
    private OrderFixtures orders;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
        orders = new OrderFixtures(api, shop, paymentGateway, admin);
        orders.company();
        assertThat(api.get("/api/v1/admin/rewards/settings", admin).json().path("pointsEnabled").asBoolean()).isFalse();
        ApiClient.Response saved = api.put("/api/v1/admin/rewards/settings", settings(true, null), admin);
        assertThat(saved.status()).as(saved.raw()).isEqualTo(200);
    }

    @AfterEach
    void switchOff() {
        api.put("/api/v1/admin/rewards/settings", settings(false, null), admin);
    }

    @Test
    void pointsAndCreditPayPartOfTheOrderAndDeliveryEarnsPointsAndReferralRewards() {
        CheckoutFixtures.Item item = shop.item("12.99", 20);
        String friend = shop.customer();
        String buyer = shop.customer();
        String friendCode = api.get("/api/v1/me/rewards", friend).json().path("referral").path("code").asText();
        String ownCode = api.get("/api/v1/me/rewards", buyer).json().path("referral").path("code").asText();
        assertThat(api.post("/api/v1/me/rewards/referral", Map.of("code", ownCode), buyer).status()).isEqualTo(400);
        ApiClient.Response referred = api.post("/api/v1/me/rewards/referral", Map.of("code", friendCode.toLowerCase()), buyer);
        assertThat(referred.json().path("referral").path("referred").asBoolean()).as(referred.raw()).isTrue();
        assertThat(api.post("/api/v1/me/rewards/referral", Map.of("code", friendCode), buyer).status()).isEqualTo(409);

        String buyerId = api.get("/api/v1/me", buyer).json().path("publicId").asText();
        adjust(buyerId, "POINTS", "1000");
        adjust(buyerId, "STORE_CREDIT", "5.00");
        assertThat(api.post("/api/v1/admin/rewards/customers/" + buyerId + "/adjust",
                Map.of("kind", "POINTS", "amount", "-5000", "note", "too much"), admin).status()).isEqualTo(422);

        String addressId = shop.address(buyer, "NJ", "08817");
        shop.add(buyer, item, 2);
        Map<String, Object> body = new HashMap<>(Map.of("addressId", addressId, "serviceLevel", "STANDARD"));
        JsonNode plain = preview(buyer, body);
        assertThat(plain.path("pricing").path("total").path("amount").asText()).isEqualTo("73.15");
        assertThat(plain.path("rewards").path("pointsBalance").asLong()).isEqualTo(1000);
        assertThat(plain.path("rewards").path("maxRedeemablePoints").asLong()).isEqualTo(1000);
        assertThat(plain.path("rewards").path("storeCreditBalance").path("amount").asText()).isEqualTo("5.00");

        body.put("redeemPoints", 50);
        assertThat(api.post("/api/v1/checkout/preview", body, buyer).status()).isEqualTo(400);
        body.put("redeemPoints", 5000);
        assertThat(api.post("/api/v1/checkout/preview", body, buyer).status()).isEqualTo(400);
        body.put("redeemPoints", 500);
        body.put("useStoreCredit", true);
        JsonNode withRewards = preview(buyer, body);
        assertThat(withRewards.path("pricing").path("pointsDiscount").path("amount").asText()).isEqualTo("5.00");
        assertThat(withRewards.path("pricing").path("storeCredit").path("amount").asText()).isEqualTo("5.00");
        assertThat(withRewards.path("pricing").path("total").path("amount").asText()).isEqualTo("63.15");
        // (25.98 - 5.00) x 2 points per dollar.
        assertThat(withRewards.path("rewards").path("pointsToEarn").asLong()).isEqualTo(41);

        body.put("expectedTotal", "63.15");
        ApiClient.Response placed = api.exchange(HttpMethod.POST, "/api/v1/orders", body, buyer,
                Map.of("Idempotency-Key", UUID.randomUUID().toString()));
        assertThat(placed.status()).as(placed.raw()).isEqualTo(201);
        assertThat(placed.json().path("pricing").path("total").path("amount").asText()).isEqualTo("63.15");
        JsonNode wallet = api.get("/api/v1/me/rewards", buyer).json();
        assertThat(wallet.path("pointsBalance").asLong()).isEqualTo(500);
        assertThat(wallet.path("storeCreditBalance").path("amount").asText()).isEqualTo("0.00");

        OrderFixtures.Order order = new OrderFixtures.Order(buyer, placed.json().path("publicId").asText(),
                placed.json().path("orderNumber").asText(), item.sku(), item.productId());
        orders.deliver(orders.ship(orders.pay(order, Money.ofMinor(6315, "USD"))));
        dispatch();
        dispatch();

        assertThat(api.get("/api/v1/me/rewards", buyer).json().path("pointsBalance").asLong()).isEqualTo(500 + 41 + 300);
        JsonNode friendWallet = api.get("/api/v1/me/rewards", friend).json();
        assertThat(friendWallet.path("pointsBalance").asLong()).isEqualTo(500);
        assertThat(friendWallet.path("referral").path("friendsRewarded").asLong()).isEqualTo(1);
        JsonNode history = api.get("/api/v1/me/rewards/history?kind=POINTS", buyer).json().path("content");
        assertThat(history.get(0).path("reason").asText()).isIn("EARNED", "REFERRAL_REFEREE");
        assertThat(api.get("/api/v1/admin/rewards/customers/" + buyerId + "/history", admin).json().path("totalElements")
                .asInt()).isGreaterThanOrEqualTo(6);
    }

    @Test
    void anExpiredOrderGivesBackPointsAndCreditAndInactivePointsLapse() {
        CheckoutFixtures.Item item = shop.item("12.99", 20);
        String buyer = shop.customer();
        String buyerId = api.get("/api/v1/me", buyer).json().path("publicId").asText();
        adjust(buyerId, "POINTS", "300");
        adjust(buyerId, "STORE_CREDIT", "2.50");
        String addressId = shop.address(buyer, "NJ", "08817");
        shop.add(buyer, item, 2);
        Map<String, Object> body = new HashMap<>(Map.of("addressId", addressId, "serviceLevel", "STANDARD",
                "redeemPoints", 300, "useStoreCredit", true, "expectedTotal", "67.65"));
        ApiClient.Response placed = api.exchange(HttpMethod.POST, "/api/v1/orders", body, buyer,
                Map.of("Idempotency-Key", UUID.randomUUID().toString()));
        assertThat(placed.status()).as(placed.raw()).isEqualTo(201);
        assertThat(api.get("/api/v1/me/rewards", buyer).json().path("pointsBalance").asLong()).isZero();

        jdbc.update("UPDATE orders SET payment_expires_at = '2020-01-01' WHERE public_id = ?",
                placed.json().path("publicId").asText());
        expiryService.expireDue(Instant.now());
        JsonNode back = api.get("/api/v1/me/rewards", buyer).json();
        assertThat(back.path("pointsBalance").asLong()).isEqualTo(300);
        assertThat(back.path("storeCreditBalance").path("amount").asText()).isEqualTo("2.50");

        api.put("/api/v1/admin/rewards/settings", settings(true, 30), admin);
        assertThat(rewardsJobs.expireInactive(Instant.now().plus(Duration.ofDays(31)))).isPositive();
        JsonNode lapsed = api.get("/api/v1/me/rewards", buyer).json();
        assertThat(lapsed.path("pointsBalance").asLong()).isZero();
        assertThat(lapsed.path("storeCreditBalance").path("amount").asText()).isEqualTo("2.50");
    }

    private void adjust(String userId, String kind, String amount) {
        ApiClient.Response response = api.post("/api/v1/admin/rewards/customers/" + userId + "/adjust",
                Map.of("kind", kind, "amount", amount, "note", "Test"), admin);
        assertThat(response.status()).as(response.raw()).isEqualTo(200);
    }

    private JsonNode preview(String token, Map<String, Object> body) {
        ApiClient.Response preview = api.post("/api/v1/checkout/preview", body, token);
        assertThat(preview.status()).as(preview.raw()).isEqualTo(200);
        return preview.json();
    }

    private void dispatch() {
        outbox.dispatchDue();
    }

    private static Map<String, Object> settings(boolean on, Integer expireDays) {
        Map<String, Object> s = new HashMap<>(Map.of("pointsEnabled", on, "earnPointsPerDollar", 2,
                "redeemPointsPerDollar", 100, "minRedeemPoints", 100, "maxRedeemPercent", 50,
                "storeCreditEnabled", on, "referralEnabled", on, "referrerRewardPoints", 500,
                "refereeRewardPoints", 300, "referralMinOrder", "10.00"));
        s.put("restoreOnFullRefund", true);
        s.put("expireAfterInactiveDays", expireDays);
        return s;
    }
}
