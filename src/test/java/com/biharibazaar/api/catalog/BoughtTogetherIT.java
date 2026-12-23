package com.biharibazaar.api.catalog;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;

class BoughtTogetherIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void productsFromPaidOrdersAreSuggestedMostOftenFirst() {
        String adminToken = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        CheckoutFixtures shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, adminToken), adminToken);
        shop.settings();
        CheckoutFixtures.Item thekua = shop.item("10.00", 50);
        CheckoutFixtures.Item khaja = shop.item("6.00", 50);
        CheckoutFixtures.Item anarsa = shop.item("7.00", 50);
        CheckoutFixtures.Item unpaid = shop.item("5.00", 50);

        String thekuaSlug = slug(thekua);
        assertThat(api.get("/api/v1/public/catalog/products/" + thekuaSlug + "/bought-together", null).json()).isEmpty();

        paidOrder(shop, List.of(thekua, khaja, anarsa));
        paidOrder(shop, List.of(thekua, khaja));
        placeOrder(shop, List.of(thekua, unpaid));

        ApiClient.Response together = api.get("/api/v1/public/catalog/products/" + slug(khaja) + "/bought-together", null);
        assertThat(together.status()).isEqualTo(200);
        assertThat(ids(together)).containsExactly(thekua.productId(), anarsa.productId());

        assertThat(api.get("/api/v1/public/catalog/products/no-such-product/bought-together", null).status()).isEqualTo(404);
    }

    private void paidOrder(CheckoutFixtures shop, List<CheckoutFixtures.Item> items) {
        String orderId = placeOrder(shop, items);
        jdbc.update("UPDATE orders SET paid_at = NOW(6) WHERE public_id = ?", orderId);
    }

    private String placeOrder(CheckoutFixtures shop, List<CheckoutFixtures.Item> items) {
        String token = shop.customer();
        String addressId = shop.address(token, "NJ", "08817");
        items.forEach(item -> shop.add(token, item, 1));
        Map<String, Object> body = new java.util.HashMap<>(Map.of("addressId", addressId, "serviceLevel", "STANDARD"));
        ApiClient.Response preview = api.post("/api/v1/checkout/preview", body, token);
        assertThat(preview.status()).as(preview.raw()).isEqualTo(200);
        body.put("expectedTotal", preview.json().path("pricing").path("total").path("amount").asText());
        ApiClient.Response placed = api.exchange(HttpMethod.POST, "/api/v1/orders", body, token,
                Map.of("Idempotency-Key", UUID.randomUUID().toString()));
        assertThat(placed.status()).as(placed.raw()).isEqualTo(201);
        return placed.json().path("publicId").asText();
    }

    private String slug(CheckoutFixtures.Item item) {
        return jdbc.queryForObject("SELECT slug FROM products WHERE public_id = ?", String.class, item.productId());
    }

    private static List<String> ids(ApiClient.Response response) {
        return StreamSupport.stream(response.json().spliterator(), false).map(p -> p.path("publicId").asText()).toList();
    }
}
