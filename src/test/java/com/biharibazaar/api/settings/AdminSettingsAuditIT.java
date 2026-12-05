package com.biharibazaar.api.settings;

import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.InventoryFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Store settings in checkout, static pages, the audit log of staff changes and what SUPPORT may do.
 */
class AdminSettingsAuditIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private StoreSettingsProvider storeSettings;

    private String admin;
    private CheckoutFixtures shop;
    private InventoryFixtures staff;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
        staff = new InventoryFixtures(api, admin);
    }

    @AfterEach
    void restoreDefaults() {
        jdbc.update("DELETE FROM store_settings");
        storeSettings.invalidate();
    }

    @Test
    void storeSettingsReplaceTheDefaultsAtCheckout() {
        JsonNode defaults = ok(api.get("/api/v1/admin/store-settings", admin)).json();
        assertThat(defaults.path("saved").asBoolean()).isFalse();
        assertThat(defaults.path("reservationTtlMinutes").asInt()).isEqualTo(15);

        CheckoutFixtures.Item item = shop.item("12.99", 10);
        String customer = shop.customer();
        String address = shop.address(customer, "NJ", "08817");
        shop.add(customer, item, 2);
        assertThat(preview(customer, address).status()).isEqualTo(200);

        Map<String, Object> settings = new HashMap<>(Map.of("minOrderValue", "30.00", "freeShippingThreshold", "25.00",
                "reservationTtlMinutes", 20, "supportEmail", "Help@Example.com", "supportWhatsapp", "+919876543210"));
        JsonNode saved = ok(api.put("/api/v1/admin/store-settings", settings, admin)).json();
        assertThat(saved.path("saved").asBoolean()).isTrue();
        assertThat(saved.path("supportEmail").asText()).isEqualTo("help@example.com");

        assertThat(preview(customer, address).errorCode()).isEqualTo("MIN_ORDER_VALUE_NOT_MET");
        settings.put("minOrderValue", "10.00");
        ok(api.put("/api/v1/admin/store-settings", settings, admin));
        JsonNode quote = ok(preview(customer, address)).json();
        assertThat(quote.path("pricing").path("freeShippingApplied").asBoolean()).isTrue();
        assertThat(quote.path("pricing").path("shippingFee").path("amountMinor").asLong()).isZero();

        JsonNode store = ok(api.get("/api/v1/public/store", null)).json();
        assertThat(store.path("supportWhatsapp").asText()).isEqualTo("+919876543210");
        assertThat(store.path("minOrderValue").path("amount").asText()).isEqualTo("10.00");
        assertThat(store.path("freeShippingThreshold").path("amount").asText()).isEqualTo("25.00");

        settings.put("reservationTtlMinutes", 3);
        settings.put("supportWhatsapp", "98765");
        assertThat(api.put("/api/v1/admin/store-settings", settings, admin).json().path("fieldErrors")).hasSize(2);
        assertThat(api.get("/api/v1/admin/store-settings", staff.staffToken("SUPPORT")).status()).isEqualTo(403);
    }

    @Test
    void pagesArePublicOnlyOncePublished() {
        assertThat(api.get("/api/v1/public/pages/terms", null).status()).isEqualTo(404);
        assertThat(api.put("/api/v1/admin/pages/careers", page(true), admin).status()).isEqualTo(404);

        ok(api.put("/api/v1/admin/pages/terms", page(false), admin));
        assertThat(api.get("/api/v1/public/pages/terms", null).status()).isEqualTo(404);
        JsonNode list = ok(api.get("/api/v1/admin/pages", admin)).json();
        assertThat(list).hasSize(5);

        JsonNode published = ok(api.put("/api/v1/admin/pages/terms", page(true), admin)).json();
        assertThat(published.path("publishedAt").isNull()).isFalse();
        JsonNode open = ok(api.get("/api/v1/public/pages/terms", null)).json();
        assertThat(open.path("body").asText()).startsWith("## Terms");
        assertThat(ok(api.get("/api/v1/public/pages", null)).raw()).contains("\"terms\"");
        assertThat(api.put("/api/v1/admin/pages/terms", Map.of("title", "", "body", "x", "published", true), admin)
                .status()).isEqualTo(400);
    }

    @Test
    void staffChangesAreAuditedWithBeforeAndAfterButCustomerActionsAreNot() {
        CheckoutFixtures.Item item = shop.item("9.99", 10);
        ok(api.put("/api/v1/admin/catalog/products/" + item.productId() + "/status", Map.of("status", "DRAFT"), admin));

        JsonNode entry = ok(api.get("/api/v1/admin/audit-logs?entityType=Product&entityId=" + item.productId(), admin))
                .json().path("content").get(0);
        assertThat(entry.path("action").asText()).isEqualTo("UPDATE");
        assertThat(entry.path("actorEmail").asText()).isEqualTo(BOOTSTRAP_ADMIN_EMAIL);
        assertThat(entry.path("actorRoles").asText()).contains("SUPER_ADMIN");
        assertThat(entry.path("changes").path("status").path("before").asText()).isEqualTo("ACTIVE");
        assertThat(entry.path("changes").path("status").path("after").asText()).isEqualTo("DRAFT");
        assertThat(entry.path("changes").has("updatedAt")).isFalse();
        assertThat(entry.path("requestMethod").asText()).isEqualTo("PUT");
        assertThat(entry.path("requestPath").asText()).endsWith("/status");
        assertThat(entry.path("traceId").asText()).isNotBlank();

        ok(api.put("/api/v1/admin/store-settings", Map.of("minOrderValue", "0.00", "reservationTtlMinutes", 15,
                "supportEmail", "support@example.com"), admin));
        JsonNode created = ok(api.get("/api/v1/admin/audit-logs?entityType=StoreSettings&action=CREATE", admin)).json()
                .path("content").get(0);
        assertThat(created.path("changes").path("reservationTtlMinutes").path("after").asInt()).isEqualTo(15);

        String customer = shop.customer();
        String address = shop.address(customer, "NJ", "08817");
        assertThat(api.get("/api/v1/admin/audit-logs?entityId=" + address, admin).json().path("content")).isEmpty();

        String userId = api.post("/api/v1/admin/users", Map.of("email", ApiClient.uniqueEmail("audit"),
                "fullName", "Audit Person", "roles", List.of("SUPPORT")), admin).json().path("publicId").asText();
        ok(api.put("/api/v1/admin/users/" + userId + "/roles", Map.of("roles", List.of("SUPPORT", "WAREHOUSE_STAFF")),
                admin));
        JsonNode userLog = ok(api.get("/api/v1/admin/audit-logs?entityType=User&entityId=" + userId, admin)).json()
                .path("content");
        assertThat(userLog.toString()).contains("\"roles\"").contains("WAREHOUSE_STAFF");
        assertThat(userLog.toString()).doesNotContain("passwordHash\":{\"before\":null,\"after\":\"$");

        assertThat(api.get("/api/v1/admin/audit-logs", staff.staffToken("SUPPORT")).status()).isEqualTo(403);
    }

    private ApiClient.Response preview(String customer, String address) {
        return api.exchange(HttpMethod.POST, "/api/v1/checkout/preview", Map.of("addressId", address,
                "serviceLevel", "STANDARD"), customer, Map.of("X-Request-Id", "it-" + UUID.randomUUID()));
    }

    private static Map<String, Object> page(boolean published) {
        return Map.of("title", "Terms of service", "body", "## Terms\n\nBe kind.", "published", published);
    }

    private static ApiClient.Response ok(ApiClient.Response response) {
        assertThat(response.status()).as(response.raw()).isIn(200, 201);
        return response;
    }
}
