package com.biharibazaar.api.preorder;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.OrderFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PreorderIT extends AbstractIntegrationTest {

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
    void aVariantWithNoStockIsSoldOnPreOrderAndShipsOnceStockArrives() {
        CheckoutFixtures.Item item = shop.item("12.99", 0);
        String slug = jdbc.queryForObject("select slug from products where public_id = ?", String.class, item.productId());
        assertThat(api.get("/api/v1/public/preorders?product=" + slug, null).json()).isEmpty();
        String early = shop.customer();
        assertThat(api.post("/api/v1/cart/items", Map.of("variantId", item.variantId(), "quantity", 2), early).errorCode())
                .isEqualTo("INSUFFICIENT_STOCK");

        LocalDate shipsOn = LocalDate.now().plusDays(30);
        Map<String, Object> settings = new HashMap<>(Map.of("enabled", true, "maxQuantity", 3, "shipsOn", shipsOn.toString(),
                "note", "New harvest"));
        assertThat(api.put("/api/v1/admin/preorders/variants/" + item.variantId(), settings, shop.customer()).status())
                .isEqualTo(403);
        ApiClient.Response saved = api.put("/api/v1/admin/preorders/variants/" + item.variantId(), settings, admin);
        assertThat(saved.status()).as(saved.raw()).isEqualTo(200);
        assertThat(saved.json().path("outOfStock").asBoolean()).isTrue();
        JsonNode info = api.get("/api/v1/public/preorders?product=" + slug, null).json().get(0);
        assertThat(info.path("available").asBoolean()).isTrue();
        assertThat(info.path("remaining").asLong()).isEqualTo(3);
        assertThat(info.path("shipsOn").asText()).isEqualTo(shipsOn.toString());

        String buyer = shop.customer();
        OrderFixtures.Order order = orders.order(buyer, item);
        assertThat(api.get("/api/v1/public/preorders?product=" + slug, null).json().get(0).path("remaining").asLong())
                .isEqualTo(1);
        String other = shop.customer();
        assertThat(api.post("/api/v1/cart/items", Map.of("variantId", item.variantId(), "quantity", 2), other).errorCode())
                .isEqualTo("INSUFFICIENT_STOCK");
        assertThat(api.post("/api/v1/cart/items", Map.of("variantId", item.variantId(), "quantity", 1), other).status())
                .isEqualTo(200);

        orders.pay(order);
        JsonNode mine = api.get("/api/v1/me/preorders", buyer).json().get(0);
        assertThat(mine.path("status").asText()).isEqualTo("CONFIRMED");
        assertThat(mine.path("orderNumber").asText()).isEqualTo(order.number());
        assertThat(mine.path("quantity").asInt()).isEqualTo(2);
        assertThat(api.post("/api/v1/warehouse/orders/" + order.id() + "/start-picking", null, admin).status())
                .isEqualTo(409);
        assertThat(api.post("/api/v1/admin/preorders/allocate", null, admin).json().path("ordersAllocated").asInt())
                .isZero();

        receive(item.sku(), 10);
        assertThat(api.get("/api/v1/admin/preorders/orders", admin).json().toString()).contains(order.number());
        assertThat(api.post("/api/v1/admin/preorders/allocate", null, admin).json().path("ordersAllocated").asInt())
                .isEqualTo(1);
        assertThat(api.get("/api/v1/me/preorders", buyer).json().get(0).path("status").asText()).isEqualTo("ALLOCATED");
        assertThat(jdbc.queryForObject("""
                select coalesce(sum(r.quantity), 0) from inventory_reservations r where r.order_reference = ?
                and r.status = 'CONFIRMED'""", Integer.class, order.number())).isEqualTo(2);
        // With stock in hand, pre-order is no longer offered.
        assertThat(api.get("/api/v1/public/preorders?product=" + slug, null).json().get(0).path("available").asBoolean())
                .isFalse();
        orders.ship(order);
        assertThat(api.get("/api/v1/admin/orders/" + order.id(), admin).json().path("order").path("status").asText()).isEqualTo("SHIPPED");
    }

    @Test
    void anUnpaidPreOrderGivesItsUnitsBackWhenCancelled() {
        CheckoutFixtures.Item item = shop.item("12.99", 0);
        api.put("/api/v1/admin/preorders/variants/" + item.variantId(), Map.of("enabled", true, "maxQuantity", 2), admin);
        String buyer = shop.customer();
        OrderFixtures.Order order = orders.order(buyer, item);
        String slug = jdbc.queryForObject("select slug from products where public_id = ?", String.class, item.productId());
        assertThat(api.get("/api/v1/public/preorders?product=" + slug, null).json().get(0).path("available").asBoolean())
                .isFalse();
        ApiClient.Response cancelled = api.post("/api/v1/orders/" + order.id() + "/cancel", Map.of("reason", "Changed my mind"),
                buyer);
        assertThat(cancelled.status()).as(cancelled.raw()).isEqualTo(200);
        assertThat(api.get("/api/v1/public/preorders?product=" + slug, null).json().get(0).path("remaining").asLong())
                .isEqualTo(2);
        assertThat(api.get("/api/v1/me/preorders", buyer).json()).isEmpty();
    }

    private void receive(String sku, int quantity) {
        jdbc.update("""
                INSERT INTO stock_batches (public_id, warehouse_id, variant_id, batch_no, expiry_date, qty_received,
                                           qty_available, qty_reserved, qty_damaged, unit_cost_minor, qc_status, status,
                                           created_at, updated_at, created_by, updated_by, version)
                VALUES (UUID(), (SELECT id FROM warehouses WHERE code = 'IN-BR-PAT-01'),
                        (SELECT id FROM product_variants WHERE sku = ?), CONCAT('PRE-', UUID_SHORT()),
                        DATE_ADD(CURRENT_DATE, INTERVAL 365 DAY), ?, ?, 0, 0, 10000, 'PASSED', 'ACTIVE',
                        UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 'test', 'test', 0)""", sku, quantity, quantity);
    }
}
