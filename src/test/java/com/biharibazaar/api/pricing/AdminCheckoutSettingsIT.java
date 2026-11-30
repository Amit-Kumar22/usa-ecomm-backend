package com.biharibazaar.api.pricing;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.InventoryFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class AdminCheckoutSettingsIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private String admin;
    private CheckoutFixtures shop;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
    }

    @Test
    void couponsCanBeManagedAndDeletedCodesStayReserved() {
        CheckoutFixtures.Item item = shop.item("2.00", 1);
        String code = CatalogFixtures.unique("SAVE");
        Map<String, Object> body = new HashMap<>(Map.of("code", code, "type", "FLAT", "amountOff", "5.00",
                "categoryIds", List.of(item.categoryId()), "productIds", List.of(item.productId())));
        ApiClient.Response created = api.post("/api/v1/admin/coupons", body, admin);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        assertThat(created.json().path("code").asText()).isEqualTo(code.toUpperCase(Locale.ROOT));
        assertThat(created.json().path("productIds").get(0).asText()).isEqualTo(item.productId());
        String path = "/api/v1/admin/coupons/" + created.json().path("publicId").asText();

        body.put("amountOff", "7.50");
        body.put("categoryIds", List.of());
        ApiClient.Response updated = api.put(path, body, admin);
        assertThat(updated.json().path("amountOff").path("amount").asText()).isEqualTo("7.50");
        assertThat(updated.json().path("categoryIds")).isEmpty();
        assertThat(api.get("/api/v1/admin/coupons?active=true&q=" + code.toLowerCase(Locale.ROOT), admin).json()
                .path("totalElements").asInt()).isEqualTo(1);
        assertThat(api.get("/api/v1/admin/coupons?sort=id", admin).status()).isEqualTo(400);

        body.put("code", code + "X");
        assertThat(api.put(path, body, admin).status()).isEqualTo(400);
        assertThat(api.delete(path, admin).status()).isEqualTo(204);
        assertThat(api.get(path, admin).status()).isEqualTo(404);
        body.put("code", code);
        assertThat(api.post("/api/v1/admin/coupons", body, admin).errorCode()).isEqualTo("COUPON_CODE_ALREADY_EXISTS");
    }

    @Test
    void invalidCouponsAreRejected() {
        Map<String, Object> base = Map.of("code", "INVALID1");
        assertFieldError(base, Map.of("type", "PERCENTAGE"), "percentOff");
        assertFieldError(base, Map.of("type", "PERCENTAGE", "percentOff", "101"), "percentOff");
        assertFieldError(base, Map.of("type", "FLAT"), "amountOff");
        assertFieldError(base, Map.of("type", "FLAT", "amountOff", "5", "percentOff", "5"), "percentOff");
        assertFieldError(base, Map.of("type", "FLAT", "amountOff", "5", "validFrom", "2027-01-01T00:00:00Z",
                "validTo", "2027-01-01T00:00:00Z"), "validTo");
        assertFieldError(base, Map.of("type", "FLAT", "amountOff", "5", "productIds", List.of("missing")), "productIds");
    }

    @Test
    void shippingZonesKeepStatesUniqueAndSlabsAreReplacedTogether() {
        String code = CatalogFixtures.unique("Z-").toUpperCase(Locale.ROOT);
        ApiClient.Response created = api.post("/api/v1/admin/shipping/zones",
                Map.of("code", code, "name", "Islands", "states", List.of("HI", "AK")), admin);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        String path = "/api/v1/admin/shipping/zones/" + created.json().path("publicId").asText();

        assertThat(api.post("/api/v1/admin/shipping/zones", Map.of("code", code + "2", "name", "Copy", "states",
                List.of("hi")), admin).errorCode()).isEqualTo("SHIPPING_ZONE_CONFLICT");
        assertThat(api.post("/api/v1/admin/shipping/zones", Map.of("code", code + "3", "name", "PR", "states",
                List.of("PR")), admin).status()).isEqualTo(400);

        String rates = path + "/rates/STANDARD";
        Map<String, Object> slab = Map.of("upToWeightG", 500, "price", "10.00");
        assertThat(api.put(rates, Map.of("slabs", List.of(slab, slab)), admin).status()).isEqualTo(400);
        for (String price : List.of("10.00", "12.00")) {
            ApiClient.Response replaced = api.put(rates,
                    Map.of("slabs", List.of(Map.of("upToWeightG", 500, "price", price))), admin);
            assertThat(replaced.json().path("rates")).hasSize(1);
            assertThat(replaced.json().path("rates").get(0).path("price").path("amount").asText()).isEqualTo(price);
        }
        assertThat(api.put(path, Map.of("code", code, "name", "Hawaii", "states", List.of("HI")), admin).json()
                .path("states")).hasSize(1);
        assertThat(api.delete(path, admin).errorCode()).isEqualTo("SHIPPING_ZONE_CONFLICT");
        assertThat(api.put(rates, Map.of("slabs", List.of()), admin).json().path("rates")).isEmpty();
        assertThat(api.delete(path, admin).status()).isEqualTo(204);
    }

    @Test
    void dutyRatesAndTaxRulesCanBeManaged() {
        String hsCode = "0" + (100 + new Random().nextInt(900)) + ".11.22";
        ApiClient.Response created = api.post("/api/v1/admin/duties/rates", Map.of("hsCode", hsCode, "ratePercent", "4.5"), admin);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        assertThat(created.json().path("hsCode").asText()).isEqualTo(hsCode.replace(".", ""));
        assertThat(api.post("/api/v1/admin/duties/rates", Map.of("hsCode", hsCode.replace(".", ""), "ratePercent", "1"), admin)
                .errorCode()).isEqualTo("DUTY_RATE_ALREADY_EXISTS");
        String path = "/api/v1/admin/duties/rates/" + created.json().path("publicId").asText();
        assertThat(api.put(path, Map.of("hsCode", hsCode, "ratePercent", "50.1234"), admin).json().path("ratePercent")
                .decimalValue()).isEqualByComparingTo("50.1234");
        assertThat(api.post("/api/v1/admin/duties/rates", Map.of("hsCode", "123", "ratePercent", "1"), admin).status())
                .isEqualTo(400);
        assertThat(api.delete(path, admin).status()).isEqualTo(204);

        assertThat(api.put("/api/v1/admin/duties/customs-fee", Map.of("fee", "5.00"), admin).status()).isEqualTo(200);
        assertThat(api.get("/api/v1/admin/duties/customs-fee", admin).json().path("configured").asBoolean()).isTrue();

        Map<String, Object> rule = Map.of("ratePercent", "4", "shippingTaxable", false, "dutiesTaxable", false, "enabled", false);
        assertThat(api.put("/api/v1/admin/sales-tax/rules/xx", rule, admin).status()).isEqualTo(400);
        assertThat(api.put("/api/v1/admin/sales-tax/rules/ny", rule, admin).json().path("stateCode").asText()).isEqualTo("NY");
    }

    @Test
    void onlyAdminsCanUseTheSettings() {
        String customer = shop.customer();
        for (String path : List.of("/api/v1/admin/coupons", "/api/v1/admin/shipping/zones", "/api/v1/admin/duties/rates",
                "/api/v1/admin/duties/customs-fee", "/api/v1/admin/sales-tax/rules")) {
            assertThat(api.get(path, null).status()).as(path).isEqualTo(401);
            assertThat(api.get(path, customer).status()).as(path).isEqualTo(403);
            assertThat(api.get(path, admin).status()).as(path).isEqualTo(200);
        }
        String support = new InventoryFixtures(api, admin).staffToken("SUPPORT");
        assertThat(api.get("/api/v1/admin/coupons", support).status()).isEqualTo(403);
    }

    private void assertFieldError(Map<String, Object> base, Map<String, Object> fields, String field) {
        Map<String, Object> body = new HashMap<>(base);
        body.putAll(fields);
        ApiClient.Response response = api.post("/api/v1/admin/coupons", body, admin);
        assertThat(response.status()).as(response.raw()).isEqualTo(400);
        assertThat(response.json().path("fieldErrors")).extracting(error -> error.path("field").asText()).contains(field);
    }
}
