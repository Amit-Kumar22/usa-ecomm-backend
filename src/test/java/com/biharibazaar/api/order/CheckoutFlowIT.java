package com.biharibazaar.api.order;

import com.biharibazaar.api.order.service.OrderExpiryService;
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

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class CheckoutFlowIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OrderExpiryService expiryService;

    private String adminToken;
    private CatalogFixtures catalog;
    private CheckoutFixtures shop;

    @BeforeEach
    void setUp() {
        adminToken = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        catalog = new CatalogFixtures(api, restTemplate, jdbc, adminToken);
        shop = new CheckoutFixtures(api, catalog, adminToken);
        shop.settings();
    }

    @Test
    void previewShowsTheFullBreakdownAndHoldsNoStock() {
        Shopper shopper = shopper("NJ", "08817");
        CheckoutFixtures.Item item = shop.item("12.99", 20);
        shop.add(shopper.token, item, 2);

        ApiClient.Response preview = preview(shopper, "STANDARD", null);

        assertThat(preview.status()).as(preview.raw()).isEqualTo(200);
        // 2 x 560 g + 250 g box = 1370 g: 35.50 standard. Duty 10%. Tax 6.625% of goods and shipping.
        assertBreakdown(preview.json().path("pricing"), "25.98", "0.00", "35.50", "2.60", "5.00", "4.07", "73.15");
        assertThat(preview.json().path("parcel").path("chargeableWeightG").asInt()).isEqualTo(1370);
        assertThat(preview.json().path("deliveryEstimate").path("label").asText()).isEqualTo("7–12 business days");
        assertThat(preview.json().path("shippingOptions")).extracting(o -> o.path("serviceLevel").asText()
                + " " + o.path("fee").path("amount").asText()).containsExactly("STANDARD 35.50", "EXPRESS 60.00");
        assertThat(preview.json().path("incoterm").asText()).isEqualTo("DDP");

        String coupon = shop.coupon(Map.of("type", "PERCENTAGE", "percentOff", "10"));
        assertBreakdown(preview(shopper, "STANDARD", coupon.toLowerCase(Locale.ROOT)).json().path("pricing"),
                "25.98", "2.60", "35.50", "2.34", "5.00", "3.90", "70.12");
        assertThat(reserved(item)).isZero();
        assertThat(api.get("/api/v1/cart", shopper.token).json().path("itemCount").asInt()).isEqualTo(2);
    }

    @Test
    void placingAnOrderHoldsStockEmptiesTheCartAndKeepsASnapshot() {
        Shopper shopper = shopper("NJ", "08817");
        CheckoutFixtures.Item item = shop.item("12.99", 20);
        shop.add(shopper.token, item, 2);
        String key = UUID.randomUUID().toString();

        ApiClient.Response placed = order(shopper, key, null, "73.15");

        assertThat(placed.status()).as(placed.raw()).isEqualTo(201);
        assertThat(placed.header("Idempotent-Replayed")).isEqualTo("false");
        JsonNode order = placed.json();
        assertThat(order.path("status").asText()).isEqualTo("PENDING_PAYMENT");
        assertThat(order.path("orderNumber").asText()).matches("ORD-\\d{4}-\\d{6}");
        assertThat(order.path("payment").path("amount").path("amountMinor").asLong()).isEqualTo(7315);
        assertThat(order.path("payment").path("orderId").asText()).isEqualTo(order.path("publicId").asText());
        assertThat(Instant.parse(order.path("payment").path("expiresAt").asText())).isAfter(Instant.now().plusSeconds(600));
        assertThat(reserved(item)).isEqualTo(2);
        assertThat(api.get("/api/v1/cart", shopper.token).json().path("items")).isEmpty();

        // Later changes to the catalog and the address do not change the order.
        jdbc.update("UPDATE product_variants SET price_amount_minor = 9999 WHERE sku = ?", item.sku());
        jdbc.update("UPDATE products SET name = 'Renamed', hs_code = '080111' WHERE public_id = ?", item.productId());
        jdbc.update("UPDATE addresses SET line1 = 'Moved' WHERE public_id = ?", shopper.addressId);
        ApiClient.Response replay = order(shopper, key, null, "73.15");

        assertThat(replay.status()).isEqualTo(201);
        assertThat(replay.header("Idempotent-Replayed")).isEqualTo("true");
        for (String field : List.of("publicId", "orderNumber", "pricing", "items", "shippingAddress", "parcel")) {
            assertThat(replay.json().path(field)).as(field).isEqualTo(order.path(field));
        }
        assertThat(replay.json().path("items").get(0).path("hsCode").asText()).isEqualTo("190590");
        assertThat(reserved(item)).isEqualTo(2);
    }

    @Test
    void idempotencyKeyIsRequiredAndBelongsToOneRequestAndOneUser() {
        Shopper shopper = shopper("NJ", "08817");
        CheckoutFixtures.Item item = shop.item("12.99", 20);
        shop.add(shopper.token, item, 2);
        String key = UUID.randomUUID().toString();

        assertThat(api.post("/api/v1/orders", body(shopper, null, "73.15"), shopper.token).status()).isEqualTo(400);
        assertThat(order(shopper, "short", null, "73.15").status()).isEqualTo(400);
        // A failed attempt does not use up the key.
        assertThat(order(shopper, key, null, "70.00").errorCode()).isEqualTo("CHECKOUT_TOTAL_CHANGED");
        assertThat(order(shopper, key, null, "73.15").status()).isEqualTo(201);
        assertThat(order(shopper, key, "OTHER", "73.15").errorCode()).isEqualTo("IDEMPOTENCY_KEY_REUSED");

        Shopper other = shopper("NJ", "08817");
        assertThat(order(other, key, null, "73.15").errorCode()).isEqualTo("CART_EMPTY");
        assertThat(api.post("/api/v1/checkout/preview", Map.of("addressId", shopper.addressId, "serviceLevel", "STANDARD"),
                other.token).status()).isEqualTo(404);
        assertThat(api.post("/api/v1/checkout/preview", Map.of(), null).status()).isEqualTo(401);
    }

    @Test
    void simultaneousRequestsWithTheSameKeyCreateOneOrder() throws Exception {
        Shopper shopper = shopper("NJ", "08817");
        CheckoutFixtures.Item item = shop.item("12.99", 20);
        shop.add(shopper.token, item, 2);
        String key = UUID.randomUUID().toString();

        List<ApiClient.Response> responses = together(8, i -> order(shopper, key, null, "73.15"));

        assertThat(responses).allSatisfy(r -> assertThat(r.status()).as(r.raw()).isEqualTo(201));
        assertThat(responses.stream().map(r -> r.json().path("publicId").asText()).distinct()).hasSize(1);
        assertThat(responses.stream().filter(r -> "false".equals(r.header("Idempotent-Replayed")))).hasSize(1);
        assertThat(reserved(item)).isEqualTo(2);
    }

    @Test
    void simultaneousRequestsWithDifferentKeysOrderACartOnce() throws Exception {
        Shopper shopper = shopper("NJ", "08817");
        CheckoutFixtures.Item item = shop.item("12.99", 20);
        shop.add(shopper.token, item, 2);

        List<ApiClient.Response> responses = together(5, i -> order(shopper, UUID.randomUUID().toString(), null, "73.15"));

        assertThat(responses.stream().filter(r -> r.status() == 201)).hasSize(1);
        assertThat(responses.stream().filter(r -> r.status() != 201))
                .allSatisfy(r -> assertThat(r.errorCode()).as(r.raw()).isEqualTo("CART_EMPTY"));
        assertThat(reserved(item)).isEqualTo(2);
    }

    @Test
    void lastCouponUseAndLastStockCannotBeTakenTwice() throws Exception {
        String coupon = shop.coupon(Map.of("type", "PERCENTAGE", "percentOff", "10", "usageLimitTotal", 1));
        CheckoutFixtures.Item plenty = shop.item("12.99", 50);
        List<Shopper> couponUsers = shoppersWith(plenty, 4);
        List<ApiClient.Response> couponOrders = together(4,
                i -> order(couponUsers.get(i), UUID.randomUUID().toString(), coupon, "70.12"));
        assertThat(couponOrders.stream().filter(r -> r.status() == 201)).hasSize(1);
        assertThat(couponOrders.stream().filter(r -> r.status() != 201))
                .allSatisfy(r -> assertThat(r.errorCode()).as(r.raw()).isEqualTo("COUPON_NOT_APPLICABLE"));
        assertThat(reserved(plenty)).isEqualTo(2);

        CheckoutFixtures.Item scarce = shop.item("12.99", 5);
        List<Shopper> buyers = shoppersWith(scarce, 4);
        List<ApiClient.Response> orders = together(4, i -> order(buyers.get(i), UUID.randomUUID().toString(), null, "73.15"));
        assertThat(orders.stream().filter(r -> r.status() == 201)).hasSize(2);
        assertThat(orders.stream().filter(r -> r.status() != 201))
                .allSatisfy(r -> assertThat(r.errorCode()).as(r.raw()).isIn("INSUFFICIENT_STOCK", "CART_NOT_READY"));
        assertThat(reserved(scarce)).isEqualTo(4);
    }

    @Test
    void unpaidOrderExpiresAndGivesBackStockCouponAndCart() {
        Shopper shopper = shopper("NJ", "08817");
        CheckoutFixtures.Item item = shop.item("12.99", 20);
        shop.add(shopper.token, item, 2);
        String coupon = shop.coupon(Map.of("type", "PERCENTAGE", "percentOff", "10", "firstOrderOnly", true,
                "usageLimitPerUser", 1));
        String key = UUID.randomUUID().toString();
        ApiClient.Response placed = order(shopper, key, coupon, "70.12");
        assertThat(placed.status()).as(placed.raw()).isEqualTo(201);

        shop.add(shopper.token, item, 1);
        assertThat(preview(shopper, "STANDARD", coupon).errorCode()).isEqualTo("COUPON_NOT_APPLICABLE");

        String orderId = placed.json().path("publicId").asText();
        expiryService.expireDue(Instant.now());
        assertThat(reserved(item)).isEqualTo(2);
        jdbc.update("UPDATE orders SET payment_expires_at = '2020-01-01' WHERE public_id = ?", orderId);
        // Past the deadline it cannot be paid, even before the job has run.
        assertThat(order(shopper, key, coupon, "70.12").json().path("payment").isMissingNode()).isTrue();

        assertThat(expiryService.expireDue(Instant.now())).isPositive();
        expiryService.expireDue(Instant.now());

        assertThat(reserved(item)).isZero();
        assertThat(api.get("/api/v1/cart", shopper.token).json().path("itemCount").asInt()).isEqualTo(3);
        ApiClient.Response replay = order(shopper, key, coupon, "70.12");
        assertThat(replay.json().path("publicId").asText()).isEqualTo(orderId);
        assertThat(replay.json().path("status").asText()).isEqualTo("EXPIRED");
        assertThat(preview(shopper, "STANDARD", coupon).status()).isEqualTo(200);
    }

    @Test
    void unpaidOrdersPerUserAreLimited() {
        Shopper shopper = shopper("NJ", "08817");
        CheckoutFixtures.Item item = shop.item("12.99", 20);
        for (int i = 0; i < 3; i++) {
            shop.add(shopper.token, item, 2);
            assertThat(order(shopper, UUID.randomUUID().toString(), null, "73.15").status()).isEqualTo(201);
        }
        shop.add(shopper.token, item, 2);
        assertThat(order(shopper, UUID.randomUUID().toString(), null, "73.15").errorCode()).isEqualTo("TOO_MANY_PENDING_ORDERS");
        assertThat(api.get("/api/v1/cart", shopper.token).json().path("itemCount").asInt()).isEqualTo(2);
    }

    @Test
    void checkoutIsRefusedWhenItCannotBeFulfilledOrPriced() {
        Shopper shopper = shopper("NJ", "08817");
        assertThat(preview(shopper, "STANDARD", null).errorCode()).isEqualTo("CART_EMPTY");
        CheckoutFixtures.Item item = shop.item("12.99", 20);
        shop.add(shopper.token, item, 3);
        assertThat(preview(shopper, "EXPRESS", null).errorCode()).isEqualTo("SHIPPING_UNAVAILABLE");
        assertThat(preview(shopper, "STANDARD", "NOPE").errorCode()).isEqualTo("COUPON_NOT_APPLICABLE");

        String california = shop.address(shopper.token, "CA", "94043");
        assertThat(preview(new Shopper(shopper.token, california), "STANDARD", null).errorCode())
                .isEqualTo("SHIPPING_UNAVAILABLE");

        jdbc.update("UPDATE product_variants SET shipping_weight_g = 7000 WHERE sku = ?", item.sku());
        assertThat(preview(shopper, "STANDARD", null).errorCode()).isEqualTo("ORDER_TOO_HEAVY");
        jdbc.update("UPDATE product_variants SET shipping_weight_g = 560 WHERE sku = ?", item.sku());

        jdbc.update("UPDATE products SET hs_code = '999999' WHERE public_id = ?", item.productId());
        ApiClient.Response noDutyRate = preview(shopper, "STANDARD", null);
        assertThat(noDutyRate.status()).isEqualTo(503);
        assertThat(noDutyRate.errorCode()).isEqualTo("DUTIES_NOT_CONFIGURED");

        catalog.stock(item.sku(), 1, 1);
        ApiClient.Response notReady = preview(shopper, "STANDARD", null);
        assertThat(notReady.errorCode()).isEqualTo("CART_NOT_READY");
        assertThat(notReady.json().path("fieldErrors").get(0).path("code").asText()).isEqualTo("INSUFFICIENT_STOCK");
    }

    private List<Shopper> shoppersWith(CheckoutFixtures.Item item, int count) {
        List<Shopper> shoppers = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Shopper shopper = shopper("NJ", "08817");
            assertThat(shop.add(shopper.token, item, 2).status()).isEqualTo(200);
            shoppers.add(shopper);
        }
        return shoppers;
    }

    private static List<ApiClient.Response> together(int count, Function<Integer, ApiClient.Response> call) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(count);
        try {
            List<Future<ApiClient.Response>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return call.apply(index);
                }));
            }
            start.countDown();
            List<ApiClient.Response> responses = new ArrayList<>();
            for (Future<ApiClient.Response> future : futures) {
                responses.add(future.get(60, TimeUnit.SECONDS));
            }
            return responses;
        } finally {
            pool.shutdownNow();
        }
    }

    private static void assertBreakdown(JsonNode pricing, String subtotal, String coupon, String shipping, String duties,
                                        String customs, String tax, String total) {
        assertThat(List.of("itemsSubtotal", "couponDiscount", "shippingFee", "importDuties", "customsFees", "salesTax", "total"))
                .extracting(field -> pricing.path(field).path("amount").asText())
                .containsExactly(subtotal, coupon, shipping, duties, customs, tax, total);
    }

    private Shopper shopper(String state, String zip) {
        String token = shop.customer();
        return new Shopper(token, shop.address(token, state, zip));
    }

    private ApiClient.Response preview(Shopper shopper, String level, String coupon) {
        Map<String, Object> body = new HashMap<>(Map.of("addressId", shopper.addressId, "serviceLevel", level));
        body.put("couponCode", coupon);
        return api.post("/api/v1/checkout/preview", body, shopper.token);
    }

    private ApiClient.Response order(Shopper shopper, String key, String coupon, String expectedTotal) {
        return api.exchange(HttpMethod.POST, "/api/v1/orders", body(shopper, coupon, expectedTotal), shopper.token,
                Map.of("Idempotency-Key", key));
    }

    private static Map<String, Object> body(Shopper shopper, String coupon, String expectedTotal) {
        Map<String, Object> body = new HashMap<>(Map.of("addressId", shopper.addressId, "serviceLevel", "STANDARD",
                "expectedTotal", expectedTotal));
        body.put("couponCode", coupon);
        return body;
    }

    private int reserved(CheckoutFixtures.Item item) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(b.qty_reserved), 0) FROM stock_batches b "
                + "JOIN product_variants v ON v.id = b.variant_id WHERE v.sku = ?", Integer.class, item.sku());
    }

    private record Shopper(String token, String addressId) {
    }
}
