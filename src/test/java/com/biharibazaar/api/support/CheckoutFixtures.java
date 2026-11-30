package com.biharibazaar.api.support;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Products, customers and checkout settings, all created through the API. The settings are shared by
 * every test class: 10% duty on HS 1905, a 5.00 customs fee, 6.625% sales tax in NJ (shipping included)
 * and one zone with NJ and NY.
 */
public class CheckoutFixtures {

    private static final String ZONE = "TEST-NE";

    private final ApiClient api;
    private final CatalogFixtures catalog;
    private final String adminToken;

    public CheckoutFixtures(ApiClient api, CatalogFixtures catalog, String adminToken) {
        this.api = api;
        this.catalog = catalog;
        this.adminToken = adminToken;
    }

    public void settings() {
        ok(api.put("/api/v1/admin/duties/customs-fee", Map.of("fee", "5.00"), adminToken));
        ok(api.put("/api/v1/admin/sales-tax/rules/nj", Map.of("ratePercent", "6.625", "shippingTaxable", true,
                "dutiesTaxable", false, "enabled", true), adminToken));
        int duty = api.post("/api/v1/admin/duties/rates", Map.of("hsCode", "1905", "ratePercent", "10"), adminToken).status();
        assertThat(duty).isIn(201, 409);
        String zoneId = null;
        for (JsonNode zone : api.get("/api/v1/admin/shipping/zones", adminToken).json()) {
            if (zone.path("code").asText().equals(ZONE)) {
                zoneId = zone.path("publicId").asText();
            }
        }
        if (zoneId == null) {
            ApiClient.Response zone = api.post("/api/v1/admin/shipping/zones",
                    Map.of("code", ZONE, "name", "North East", "states", List.of("nj", "NY")), adminToken);
            assertThat(zone.status()).as(zone.raw()).isEqualTo(201);
            zoneId = zone.json().path("publicId").asText();
        }
        ok(api.put("/api/v1/admin/shipping/zones/" + zoneId + "/rates/STANDARD", Map.of("slabs", List.of(
                Map.of("upToWeightG", 5000, "price", "35.50"), Map.of("upToWeightG", 1000, "price", "20.00"))), adminToken));
        ok(api.put("/api/v1/admin/shipping/zones/" + zoneId + "/rates/EXPRESS", Map.of("slabs", List.of(
                Map.of("upToWeightG", 1370, "price", "60.00"))), adminToken));
    }

    /**
     * An active product with one variant (560 g, at most 10 per order) and stock.
     */
    public Item item(String price, int stock) {
        String categoryId = catalog.category(CatalogFixtures.unique("Checkout "), null).path("publicId").asText();
        String prefix = CatalogFixtures.unique("CHK").toUpperCase(Locale.ROOT);
        JsonNode product = catalog.activeProduct(CatalogFixtures.unique("Thekua "), categoryId, List.of("test"), prefix, price);
        catalog.stock(prefix + "-0", stock, 1);
        return new Item(product.path("publicId").asText(), product.path("variants").get(0).path("publicId").asText(),
                prefix + "-0", categoryId);
    }

    public String customer() {
        return api.registerVerified(ApiClient.uniqueEmail("shopper")).accessToken();
    }

    public String address(String token, String state, String zip) {
        ApiClient.Response created = api.post("/api/v1/me/addresses", Map.of("addressType", "HOME", "fullName", "Asha Kumari",
                "phone", "+12015550123", "line1", "12 Main Street", "city", "Edison", "state", state, "zip", zip), token);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        return created.json().path("publicId").asText();
    }

    public ApiClient.Response add(String token, Item item, int quantity) {
        return api.post("/api/v1/cart/items", Map.of("variantId", item.variantId(), "quantity", quantity), token);
    }

    public String coupon(Map<String, Object> fields) {
        String code = CatalogFixtures.unique("C").toUpperCase(Locale.ROOT);
        Map<String, Object> body = new HashMap<>(fields);
        body.put("code", code);
        ApiClient.Response created = api.post("/api/v1/admin/coupons", body, adminToken);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        return code;
    }

    private static void ok(ApiClient.Response response) {
        assertThat(response.status()).as(response.raw()).isEqualTo(200);
    }

    public record Item(String productId, String variantId, String sku, String categoryId) {
    }
}
