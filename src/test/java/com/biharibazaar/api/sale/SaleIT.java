package com.biharibazaar.api.sale;

import com.biharibazaar.api.sale.service.SaleRunner;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;

class SaleIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SaleRunner runner;

    private String admin;
    private CheckoutFixtures shop;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
    }

    @Test
    void pricesDropAtTheStartAndComeBackAtTheEnd() {
        CheckoutFixtures.Item thekua = shop.item("10.00", 10);
        CheckoutFixtures.Item khaja = shop.item("7.99", 10);
        Instant start = Instant.now().plus(Duration.ofHours(1));
        Instant end = start.plus(Duration.ofHours(2));
        JsonNode sale = create(Map.of("name", "Flash " + UUID.randomUUID().toString().substring(0, 6),
                "percentOff", "20", "startsAt", start.toString(), "endsAt", end.toString(),
                "productIds", List.of(thekua.productId()), "categoryIds", List.of(khaja.categoryId())));
        String saleId = sale.path("saleId").asText();
        assertThat(sale.path("status").asText()).isEqualTo("SCHEDULED");
        assertThat(sale.path("products")).hasSize(2);
        assertThat(slugs(api.get("/api/v1/public/sales", null).json())).contains(sale.path("slug").asText());

        runner.runDue(start.plusSeconds(1));
        assertThat(price(thekua)).isEqualTo("8.00/10.00");
        assertThat(price(khaja)).isEqualTo("6.39/7.99");
        JsonNode running = api.get("/api/v1/admin/sales/" + saleId, admin).json();
        assertThat(running.path("status").asText()).isEqualTo("RUNNING");
        assertThat(running.path("discountedVariants").asInt()).isEqualTo(2);
        assertThat(api.put("/api/v1/admin/sales/" + saleId, Map.of("name", "x", "percentOff", "10",
                "startsAt", start.toString(), "endsAt", end.toString(), "productIds", List.of(thekua.productId())), admin)
                .status()).isEqualTo(409);

        // A second running sale on the same product does not stack.
        JsonNode other = create(Map.of("name", "Other", "percentOff", "50", "startsAt", start.toString(),
                "endsAt", end.toString(), "productIds", List.of(thekua.productId())));
        runner.runDue(start.plusSeconds(2));
        assertThat(price(thekua)).isEqualTo("8.00/10.00");
        assertThat(api.get("/api/v1/admin/sales/" + other.path("saleId").asText(), admin).json()
                .path("discountedVariants").asInt()).isZero();

        // Staff change one price during the sale; that one is kept at the end.
        jdbc.update("UPDATE product_variants SET price_amount_minor = 699 WHERE public_id = ?", khaja.variantId());
        runner.runDue(end.plusSeconds(1));
        assertThat(api.get("/api/v1/admin/sales/" + saleId, admin).json().path("status").asText()).isEqualTo("ENDED");
        assertThat(price(thekua)).isEqualTo("10.00/-");
        assertThat(price(khaja)).isEqualTo("6.99/7.99");
        assertThat(slugs(api.get("/api/v1/public/sales", null).json())).doesNotContain(sale.path("slug").asText());
    }

    @Test
    void stoppingARunningSaleRestoresPricesAndValidationHolds() {
        CheckoutFixtures.Item item = shop.item("12.00", 10);
        jdbc.update("UPDATE product_variants SET compare_at_amount_minor = 1500, compare_at_currency = 'USD' "
                + "WHERE public_id = ?", item.variantId());
        Instant now = Instant.now();
        String saleId = create(Map.of("name", "Now", "percentOff", "25", "startsAt", now.minusSeconds(60).toString(),
                "endsAt", now.plus(Duration.ofDays(1)).toString(), "productIds", List.of(item.productId())))
                .path("saleId").asText();
        runner.runDue(now);
        assertThat(price(item)).isEqualTo("9.00/15.00");

        ApiClient.Response stopped = api.post("/api/v1/admin/sales/" + saleId + "/stop", null, admin);
        assertThat(stopped.json().path("status").asText()).as(stopped.raw()).isEqualTo("ENDED");
        assertThat(price(item)).isEqualTo("12.00/15.00");
        assertThat(api.post("/api/v1/admin/sales/" + saleId + "/stop", null, admin).status()).isEqualTo(409);

        Map<String, Object> bad = new HashMap<>(Map.of("name", "Bad", "percentOff", "10",
                "startsAt", now.plusSeconds(3600).toString(), "endsAt", now.plusSeconds(60).toString()));
        assertThat(api.post("/api/v1/admin/sales", bad, admin).status()).isEqualTo(400);
        bad.put("percentOff", "95");
        assertThat(api.post("/api/v1/admin/sales", bad, admin).status()).isEqualTo(400);
        assertThat(api.get("/api/v1/admin/sales", shop.customer()).status()).isEqualTo(403);
    }

    private JsonNode create(Map<String, Object> body) {
        ApiClient.Response created = api.post("/api/v1/admin/sales", body, admin);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        return created.json();
    }

    private String price(CheckoutFixtures.Item item) {
        String slug = jdbc.queryForObject("SELECT slug FROM products WHERE public_id = ?", String.class, item.productId());
        JsonNode variant = api.get("/api/v1/public/catalog/products/" + slug, null).json().path("variants").get(0);
        JsonNode compare = variant.path("compareAtPrice");
        return variant.path("price").path("amount").asText() + "/"
                + (compare.isMissingNode() || compare.isNull() ? "-" : compare.path("amount").asText());
    }

    private static List<String> slugs(JsonNode sales) {
        return StreamSupport.stream(sales.spliterator(), false).map(s -> s.path("slug").asText()).toList();
    }
}
