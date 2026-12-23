package com.biharibazaar.api.segment;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.OrderFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SegmentIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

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
    }

    @Test
    void segmentsFindCustomersByTheirOrdersAndLimitCoupons() {
        CheckoutFixtures.Item item = shop.item("12.99", 50);
        String buyer = shop.customer();
        orders.pay(orders.order(buyer, item));
        String buyerEmail = api.get("/api/v1/me", buyer).json().path("email").asText();
        String newcomer = shop.customer();

        Map<String, Object> rules = new HashMap<>(Map.of("name", CatalogFixtures.unique("Buyers "), "minOrders", 1,
                "minSpend", "50.00", "orderedWithinDays", 30, "states", List.of("nj")));
        JsonNode preview = api.post("/api/v1/admin/segments/preview", rules, admin).json();
        assertThat(preview.path("customerCount").asLong()).as(preview.toString()).isPositive();
        assertThat(api.post("/api/v1/admin/segments/preview", Map.of("name", "x", "states", List.of("NJX")), admin)
                .status()).isEqualTo(400);

        ApiClient.Response created = api.post("/api/v1/admin/segments", rules, admin);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        String segmentId = created.json().path("segmentId").asText();
        assertThat(created.json().path("states").get(0).asText()).isEqualTo("NJ");
        assertThat(api.post("/api/v1/admin/segments", rules, admin).status()).isEqualTo(409);
        assertThat(api.post("/api/v1/admin/segments", rules, buyer).status()).isEqualTo(403);

        ResponseEntity<String> csv = restTemplate.exchange("/api/v1/admin/segments/" + segmentId + "/export",
                HttpMethod.GET, new HttpEntity<>(auth(admin)), String.class);
        assertThat(csv.getStatusCode().value()).isEqualTo(200);
        assertThat(csv.getHeaders().getFirst("Content-Type")).startsWith("text/csv");
        assertThat(csv.getBody()).startsWith("user_id,email,").contains("\"" + buyerEmail + "\"");
        assertThat(csv.getBody()).doesNotContain(api.get("/api/v1/me", newcomer).json().path("email").asText());

        String coupon = shop.coupon(Map.of("type", "PERCENTAGE", "percentOff", "10"));
        ApiClient.Response linked = api.put("/api/v1/admin/segments/" + segmentId + "/coupons",
                Map.of("couponCodes", List.of(coupon.toLowerCase())), admin);
        assertThat(linked.json().path("couponCodes").get(0).asText()).as(linked.raw()).isEqualTo(coupon);
        assertThat(api.put("/api/v1/admin/segments/" + segmentId + "/coupons", Map.of("couponCodes", List.of("NOPE")),
                admin).status()).isEqualTo(400);

        assertThat(preview(buyer, item, coupon).status()).isEqualTo(200);
        ApiClient.Response refused = preview(newcomer, item, coupon);
        assertThat(refused.raw()).contains("not available for your account");

        assertThat(api.delete("/api/v1/admin/segments/" + segmentId, admin).status()).isEqualTo(204);
        assertThat(preview(newcomer, item, coupon).status()).isEqualTo(200);
    }

    private ApiClient.Response preview(String token, CheckoutFixtures.Item item, String coupon) {
        String addressId = shop.address(token, "NJ", "08817");
        shop.add(token, item, 1);
        Map<String, Object> body = new HashMap<>(Map.of("addressId", addressId, "serviceLevel", "STANDARD"));
        body.put("couponCode", coupon);
        return api.post("/api/v1/checkout/preview", body, token);
    }

    private static HttpHeaders auth(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }
}
