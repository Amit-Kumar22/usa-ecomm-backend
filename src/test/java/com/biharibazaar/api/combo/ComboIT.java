package com.biharibazaar.api.combo;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;

class ComboIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private String adminToken;
    private CheckoutFixtures shop;

    @BeforeEach
    void setUp() {
        adminToken = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, adminToken), adminToken);
        shop.settings();
    }

    @Test
    void comboIsListedAddedToCartAndDiscountedThroughToTheOrder() {
        CheckoutFixtures.Item thekua = shop.item("10.00", 20);
        CheckoutFixtures.Item khaja = shop.item("6.00", 20);
        JsonNode combo = createCombo(Map.of("name", "Chhath Combo " + UUID.randomUUID().toString().substring(0, 6),
                "discountType", "PERCENTAGE", "percentOff", "20", "active", true,
                "items", List.of(Map.of("variantId", thekua.variantId(), "quantity", 1),
                        Map.of("variantId", khaja.variantId(), "quantity", 1))));
        String comboId = combo.path("comboId").asText();
        assertThat(combo.path("setPrice").path("amount").asText()).isEqualTo("16.00");
        assertThat(combo.path("comboPrice").path("amount").asText()).isEqualTo("12.80");
        assertThat(combo.path("saving").path("amount").asText()).isEqualTo("3.20");
        assertThat(combo.path("available").asBoolean()).isTrue();

        ApiClient.Response listed = api.get("/api/v1/public/combos", null);
        assertThat(ids(listed.json())).contains(comboId);
        String productSlug = combo.path("items").get(0).path("productSlug").asText();
        assertThat(ids(api.get("/api/v1/public/combos?product=" + productSlug, null).json())).containsExactly(comboId);
        assertThat(api.get("/api/v1/public/combos/" + combo.path("slug").asText(), null).status()).isEqualTo(200);

        // A guest adds two sets.
        ApiClient.Response guestCart = api.post("/api/v1/cart/combos/" + comboId + "?sets=2", null);
        assertThat(guestCart.status()).as(guestCart.raw()).isEqualTo(200);
        assertThat(guestCart.json().path("itemCount").asInt()).isEqualTo(4);
        assertThat(guestCart.json().path("comboDiscount").path("amount").asText()).isEqualTo("6.40");
        assertThat(guestCart.json().path("combos").get(0).path("sets").asInt()).isEqualTo(2);
        assertThat(guestCart.json().path("cartToken").asText()).isNotBlank();

        // A customer buys one set with a coupon on top.
        String token = shop.customer();
        String addressId = shop.address(token, "NJ", "08817");
        assertThat(api.post("/api/v1/cart/combos/" + comboId, null, token).status()).isEqualTo(200);
        String coupon = shop.coupon(Map.of("type", "PERCENTAGE", "percentOff", "10"));
        Map<String, Object> body = new HashMap<>(Map.of("addressId", addressId, "serviceLevel", "STANDARD", "couponCode", coupon));
        ApiClient.Response preview = api.post("/api/v1/checkout/preview", body, token);
        assertThat(preview.status()).as(preview.raw()).isEqualTo(200);
        JsonNode pricing = preview.json().path("pricing");
        assertThat(pricing.path("comboDiscount").path("amount").asText()).isEqualTo("3.20");
        // The coupon applies to what is left after the combo: 10% of 12.80.
        assertThat(pricing.path("couponDiscount").path("amount").asText()).isEqualTo("1.28");
        assertThat(preview.json().path("combos").get(0).path("comboId").asText()).isEqualTo(comboId);

        body.put("expectedTotal", pricing.path("total").path("amount").asText());
        ApiClient.Response placed = api.exchange(HttpMethod.POST, "/api/v1/orders", body, token,
                Map.of("Idempotency-Key", UUID.randomUUID().toString()));
        assertThat(placed.status()).as(placed.raw()).isEqualTo(201);
        assertThat(placed.json().path("pricing").path("comboDiscount").path("amount").asText()).isEqualTo("3.20");
        long itemCombo = StreamSupport.stream(placed.json().path("items").spliterator(), false)
                .mapToLong(item -> item.path("comboDiscount").path("amountMinor").asLong()).sum();
        assertThat(itemCombo).isEqualTo(320);
    }

    @Test
    void deletedOrIncompleteCombosDoNotApply() {
        CheckoutFixtures.Item a = shop.item("8.00", 10);
        CheckoutFixtures.Item b = shop.item("4.00", 10);
        String comboId = createCombo(Map.of("name", "Flat Combo", "discountType", "FLAT", "amountOff", "2.50",
                "active", true, "items", List.of(Map.of("variantId", a.variantId(), "quantity", 2),
                        Map.of("variantId", b.variantId(), "quantity", 1)))).path("comboId").asText();

        String token = shop.customer();
        shop.add(token, a, 3);
        shop.add(token, b, 1);
        JsonNode cart = api.get("/api/v1/cart", token).json();
        assertThat(cart.path("comboDiscount").path("amount").asText()).isEqualTo("2.50");

        assertThat(api.put("/api/v1/cart/items/" + b.variantId(), Map.of("quantity", 0), token).status()).isIn(200, 400);
        api.delete("/api/v1/cart/items/" + b.variantId(), token);
        assertThat(api.get("/api/v1/cart", token).json().path("comboDiscount").path("amount").asText()).isEqualTo("0.00");

        shop.add(token, b, 1);
        assertThat(api.delete("/api/v1/admin/combos/" + comboId, adminToken).status()).isEqualTo(204);
        assertThat(api.get("/api/v1/cart", token).json().path("comboDiscount").path("amount").asText()).isEqualTo("0.00");
        assertThat(api.post("/api/v1/cart/combos/" + comboId, null, token).status()).isEqualTo(404);
    }

    @Test
    void invalidCombosAreRejected() {
        CheckoutFixtures.Item a = shop.item("8.00", 10);
        ApiClient.Response wrongFields = api.post("/api/v1/admin/combos", Map.of("name", "Bad", "discountType", "FLAT",
                "percentOff", "10", "active", true, "items", List.of(Map.of("variantId", a.variantId(), "quantity", 2))),
                adminToken);
        assertThat(wrongFields.status()).isEqualTo(400);

        ApiClient.Response oneUnit = api.post("/api/v1/admin/combos", Map.of("name", "Tiny", "discountType", "PERCENTAGE",
                "percentOff", "10", "active", true, "items", List.of(Map.of("variantId", a.variantId(), "quantity", 1))),
                adminToken);
        assertThat(oneUnit.status()).isEqualTo(400);

        ApiClient.Response unknown = api.post("/api/v1/admin/combos", Map.of("name", "Ghost", "discountType", "PERCENTAGE",
                "percentOff", "10", "active", true, "items", List.of(Map.of("variantId", UUID.randomUUID().toString(),
                        "quantity", 2))), adminToken);
        assertThat(unknown.status()).isEqualTo(400);

        String customer = shop.customer();
        assertThat(api.get("/api/v1/admin/combos", customer).status()).isEqualTo(403);
    }

    private JsonNode createCombo(Map<String, Object> body) {
        ApiClient.Response created = api.post("/api/v1/admin/combos", body, adminToken);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        return created.json();
    }

    private static List<String> ids(JsonNode combos) {
        return StreamSupport.stream(combos.spliterator(), false).map(c -> c.path("comboId").asText()).toList();
    }
}
