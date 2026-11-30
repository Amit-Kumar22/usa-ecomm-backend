package com.biharibazaar.api.cart;

import com.biharibazaar.api.cart.service.CartService;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class CartAndWishlistIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CartService cartService;

    private String adminToken;
    private CatalogFixtures catalog;
    private CheckoutFixtures shop;

    @BeforeEach
    void setUp() {
        adminToken = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        catalog = new CatalogFixtures(api, restTemplate, jdbc, adminToken);
        shop = new CheckoutFixtures(api, catalog, adminToken);
    }

    @Test
    void guestCartUsesAServerGeneratedTokenAndStoresOnlyItsHash() {
        CheckoutFixtures.Item item = shop.item("12.99", 20);
        String chosen = UUID.randomUUID().toString();
        ApiClient.Response added = guestAdd(chosen, item, 2);
        assertThat(added.status()).as(added.raw()).isEqualTo(200);
        String token = added.json().path("cartToken").asText();

        assertThat(token).hasSize(36).isNotEqualTo(chosen);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM carts WHERE token_hash = ?", Integer.class, token)).isZero();
        JsonNode cart = guest(HttpMethod.GET, "/api/v1/cart", null, token).json();
        assertThat(cart.path("itemCount").asInt()).isEqualTo(2);
        assertThat(cart.path("subtotal").path("amount").asText()).isEqualTo("25.98");
        assertThat(cart.path("readyForCheckout").asBoolean()).isTrue();
        assertThat(guest(HttpMethod.GET, "/api/v1/cart", null, chosen).json().path("items")).isEmpty();
        assertThat(api.get("/api/v1/cart", null).json().path("itemCount").asInt()).isZero();

        String line = "/api/v1/cart/items/" + item.variantId();
        assertThat(guest(HttpMethod.PUT, line, Map.of("quantity", 5), token).json().path("itemCount").asInt()).isEqualTo(5);
        assertThat(guest(HttpMethod.DELETE, line, null, token).json().path("items")).isEmpty();
        assertThat(guest(HttpMethod.DELETE, line, null, token).status()).isEqualTo(404);
        assertThat(guest(HttpMethod.POST, "/api/v1/cart/merge", null, token).status()).isEqualTo(401);
    }

    @Test
    void quantityLimitsStockAndAvailabilityAreEnforced() {
        String customer = shop.customer();
        CheckoutFixtures.Item item = shop.item("5.00", 12);
        CheckoutFixtures.Item scarce = shop.item("5.00", 3);

        assertThat(shop.add(customer, item, 8).status()).isEqualTo(200);
        assertThat(shop.add(customer, item, 3).errorCode()).isEqualTo("MAX_QUANTITY_EXCEEDED");
        ApiClient.Response tooMany = shop.add(customer, scarce, 4);
        assertThat(tooMany.status()).isEqualTo(409);
        assertThat(tooMany.errorCode()).isEqualTo("INSUFFICIENT_STOCK");
        assertThat(shop.add(customer, item, 0).status()).isEqualTo(400);
        assertThat(shop.add(customer, new CheckoutFixtures.Item("", UUID.randomUUID().toString(), "", ""), 1).status())
                .isEqualTo(404);

        api.put("/api/v1/admin/catalog/products/" + scarce.productId() + "/status", Map.of("status", "ARCHIVED"), adminToken);
        assertThat(shop.add(customer, scarce, 1).errorCode()).isEqualTo("PRODUCT_UNAVAILABLE");
        assertThat(api.get("/api/v1/cart", customer).json().path("itemCount").asInt()).isEqualTo(8);
    }

    @Test
    void everyReadReportsPriceStockAndAvailabilityChanges() {
        String customer = shop.customer();
        CheckoutFixtures.Item item = shop.item("10.00", 10);
        shop.add(customer, item, 4);

        jdbc.update("UPDATE product_variants SET price_amount_minor = 1250 WHERE sku = ?", item.sku());
        for (int read = 0; read < 2; read++) {
            JsonNode line = line(customer);
            assertThat(line.path("issues")).extracting(JsonNode::asText).containsExactly("PRICE_CHANGED");
            assertThat(line.path("previousUnitPrice").path("amount").asText()).isEqualTo("10.00");
            assertThat(line.path("lineTotal").path("amount").asText()).isEqualTo("50.00");
        }
        assertThat(api.get("/api/v1/cart", customer).json().path("readyForCheckout").asBoolean()).isTrue();
        assertThat(api.post("/api/v1/cart/accept-prices", null, customer).status()).isEqualTo(200);
        assertThat(line(customer).path("issues")).isEmpty();

        catalog.stock(item.sku(), 2, 1);
        assertThat(line(customer).path("issues")).extracting(JsonNode::asText).containsExactly("INSUFFICIENT_STOCK");
        assertThat(line(customer).path("maxQuantity").asInt()).isEqualTo(2);
        catalog.stock(item.sku(), 0, 1);
        assertThat(line(customer).path("issues")).extracting(JsonNode::asText).containsExactly("OUT_OF_STOCK");

        // Hiding the category hides its products.
        jdbc.update("UPDATE categories SET active = FALSE WHERE public_id = ?", item.categoryId());
        JsonNode cart = api.get("/api/v1/cart", customer).json();
        assertThat(cart.path("items").get(0).path("issues")).extracting(JsonNode::asText).containsExactly("UNAVAILABLE");
        assertThat(cart.path("subtotal").path("amountMinor").asLong()).isZero();
        assertThat(cart.path("readyForCheckout").asBoolean()).isFalse();
    }

    @Test
    void guestCartMergesOnLoginOnceAndUpToTheLimit() {
        String email = ApiClient.uniqueEmail("merge");
        String customer = api.registerVerified(email).accessToken();
        CheckoutFixtures.Item shared = shop.item("3.00", 50);
        CheckoutFixtures.Item guestOnly = shop.item("4.00", 50);
        shop.add(customer, shared, 7);
        String token = guestAdd(null, shared, 6).json().path("cartToken").asText();
        guestAdd(token, guestOnly, 2);

        for (int login = 0; login < 2; login++) {
            ApiClient.Response response = guest(HttpMethod.POST, "/api/v1/auth/login",
                    Map.of("email", email, "password", ApiClient.PASSWORD), token);
            assertThat(response.status()).as(response.raw()).isEqualTo(200);
            Map<String, Integer> quantities = new HashMap<>();
            for (JsonNode line : api.get("/api/v1/cart", response.json().path("accessToken").asText()).json().path("items")) {
                quantities.put(line.path("variantId").asText(), line.path("quantity").asInt());
            }
            assertThat(quantities).isEqualTo(Map.of(shared.variantId(), 10, guestOnly.variantId(), 2));
        }
        assertThat(guest(HttpMethod.GET, "/api/v1/cart", null, token).json().path("items")).isEmpty();
    }

    @Test
    void guestCartAlsoMergesWhenANewCustomerVerifiesTheirEmail() {
        CheckoutFixtures.Item item = shop.item("4.00", 50);
        String token = guestAdd(null, item, 2).json().path("cartToken").asText();
        String email = ApiClient.uniqueEmail("newcomer");
        String code = api.register(email, ApiClient.PASSWORD);

        ApiClient.Response verified = guest(HttpMethod.POST, "/api/v1/auth/verify-email",
                Map.of("email", email, "code", code), token);

        assertThat(api.get("/api/v1/cart", verified.json().path("accessToken").asText()).json().path("itemCount").asInt())
                .isEqualTo(2);
    }

    @Test
    void simultaneousFirstAddsShareOneCartAndLoseNothing() throws Exception {
        String customer = shop.customer();
        CheckoutFixtures.Item item = shop.item("2.00", 50);
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            calls.add(() -> shop.add(customer, item, 1).status());
        }
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            for (Future<Integer> result : pool.invokeAll(calls)) {
                assertThat(result.get()).isEqualTo(200);
            }
        } finally {
            pool.shutdownNow();
        }
        JsonNode cart = api.get("/api/v1/cart", customer).json();
        assertThat(cart.path("items")).hasSize(1);
        assertThat(cart.path("itemCount").asInt()).isEqualTo(8);
    }

    @Test
    void onlyIdleGuestCartsArePurged() {
        CheckoutFixtures.Item item = shop.item("2.00", 50);
        String idle = guestAdd(null, item, 1).json().path("cartToken").asText();
        jdbc.update("UPDATE carts SET last_activity_at = '2020-01-01' WHERE token_hash IS NOT NULL");
        String fresh = guestAdd(null, item, 1).json().path("cartToken").asText();
        String customer = shop.customer();
        shop.add(customer, item, 1);
        jdbc.update("UPDATE carts SET last_activity_at = '2020-01-01' WHERE user_id IS NOT NULL");

        assertThat(cartService.purgeIdleGuestCarts()).isPositive();

        assertThat(guest(HttpMethod.GET, "/api/v1/cart", null, idle).json().path("items")).isEmpty();
        assertThat(guest(HttpMethod.GET, "/api/v1/cart", null, fresh).json().path("items")).hasSize(1);
        assertThat(api.get("/api/v1/cart", customer).json().path("items")).hasSize(1);
    }

    @Test
    void wishlistAddsRemovesAndRevivesProductsAndAccountDeletionClearsEverything() {
        String customer = shop.customer();
        CheckoutFixtures.Item first = shop.item("2.00", 5);
        CheckoutFixtures.Item second = shop.item("3.00", 5);
        String firstPath = "/api/v1/me/wishlist/" + first.productId();
        assertThat(api.put(firstPath, null, customer).status()).isEqualTo(204);
        assertThat(api.put(firstPath, null, customer).status()).isEqualTo(204);
        assertThat(api.put("/api/v1/me/wishlist/" + second.productId(), null, customer).status()).isEqualTo(204);
        assertThat(api.put("/api/v1/me/wishlist/" + UUID.randomUUID(), null, customer).status()).isEqualTo(404);
        assertThat(wishlist(customer)).containsExactly(second.productId(), first.productId());

        assertThat(api.delete(firstPath, customer).status()).isEqualTo(204);
        assertThat(api.delete(firstPath, customer).status()).isEqualTo(204);
        assertThat(wishlist(customer)).containsExactly(second.productId());
        api.put(firstPath, null, customer);
        assertThat(wishlist(customer)).containsExactly(first.productId(), second.productId());

        api.put("/api/v1/admin/catalog/products/" + second.productId() + "/status", Map.of("status", "ARCHIVED"), adminToken);
        JsonNode page = api.get("/api/v1/me/wishlist", customer).json();
        assertThat(page.path("content").get(1).path("available").asBoolean()).isFalse();
        assertThat(api.get("/api/v1/me/wishlist?size=101", customer).status()).isEqualTo(400);
        assertThat(api.get("/api/v1/me/wishlist", null).status()).isEqualTo(401);

        shop.add(customer, first, 1);
        String userId = api.get("/api/v1/me", customer).json().path("publicId").asText();
        ApiClient.Response deleted = api.post("/api/v1/me/account-deletion", Map.of("currentPassword", ApiClient.PASSWORD), customer);
        assertThat(deleted.status()).as(deleted.raw()).isBetween(200, 204);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM carts c JOIN users u ON u.id = c.user_id WHERE u.public_id = ?",
                Integer.class, userId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM wishlist_items w JOIN users u ON u.id = w.user_id "
                + "WHERE u.public_id = ? AND w.deleted_at IS NULL", Integer.class, userId)).isZero();
    }

    private List<String> wishlist(String token) {
        List<String> ids = new ArrayList<>();
        api.get("/api/v1/me/wishlist", token).json().path("content")
                .forEach(item -> ids.add(item.path("product").path("publicId").asText()));
        return ids;
    }

    private JsonNode line(String token) {
        return api.get("/api/v1/cart", token).json().path("items").get(0);
    }

    private ApiClient.Response guestAdd(String token, CheckoutFixtures.Item item, int quantity) {
        return guest(HttpMethod.POST, "/api/v1/cart/items", Map.of("variantId", item.variantId(), "quantity", quantity), token);
    }

    private ApiClient.Response guest(HttpMethod method, String path, Object body, String cartToken) {
        return api.exchange(method, path, body, null, cartToken == null ? Map.of() : Map.of("X-Cart-Token", cartToken));
    }
}
