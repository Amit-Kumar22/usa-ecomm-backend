package com.biharibazaar.api.catalog;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient.Response;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.InventoryFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Clothing: sizes, colours, size chart, publishing rules, storefront filters and stock without expiry.
 */
class ApparelCatalogIT extends AbstractIntegrationTest {

    private static final String PRODUCTS = "/api/v1/admin/catalog/products";

    @Autowired
    private JdbcTemplate jdbc;

    private String admin;
    private CatalogFixtures catalog;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        catalog = new CatalogFixtures(api, restTemplate, jdbc, admin);
    }

    @Test
    void aLehengaIsListedWithSizesColoursAndASizeChartAndFiltered() {
        JsonNode category = catalog.category(CatalogFixtures.unique("Lehenga "), null);
        String categoryId = category.path("publicId").asText();
        String categorySlug = category.path("slug").asText();
        Response created = api.post(PRODUCTS, lehenga(categoryId, "6204.42"), admin);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        JsonNode product = created.json();
        assertThat(product.path("productType").asText()).isEqualTo("APPAREL");
        assertThat(product.path("veg").asBoolean()).as("food fields are cleared").isFalse();
        assertThat(product.path("ingredients").isNull() || product.path("ingredients").isMissingNode()).isTrue();
        assertThat(product.path("apparel").path("sizeChart").path("rows")).extracting(row -> row.path("size").asText())
                .containsExactly("S", "M");
        String productId = product.path("publicId").asText();

        String prefix = CatalogFixtures.unique("LHG").toUpperCase(Locale.ROOT);
        Response noSize = api.post(PRODUCTS + "/" + productId + "/variants", variant(prefix + "-X", null, null, null), admin);
        assertThat(noSize.status()).isEqualTo(400);
        assertThat(noSize.raw()).contains("size");
        Response small = api.post(PRODUCTS + "/" + productId + "/variants",
                variant(prefix + "-S", "s", "Maroon", "#8b1a2b"), admin);
        assertThat(small.status()).as(small.raw()).isEqualTo(201);
        JsonNode smallVariant = small.json().path("variants").get(0);
        assertThat(smallVariant.path("size").asText()).isEqualTo("S");
        assertThat(smallVariant.path("name").asText()).isEqualTo("S / Maroon");
        assertThat(smallVariant.path("colourHex").asText()).isEqualTo("#8B1A2B");
        assertThat(api.post(PRODUCTS + "/" + productId + "/variants", variant(prefix + "-S2", "S", "maroon", null), admin)
                .status()).as("same size and colour").isEqualTo(400);
        ok(api.post(PRODUCTS + "/" + productId + "/variants", variant(prefix + "-XXL", "2xl", "Maroon", "#8B1A2B"), admin), 201);
        ok(api.post(PRODUCTS + "/" + productId + "/variants", variant(prefix + "-M", "M", "Rani Pink", "#D63384"), admin), 201);
        ok(api.post(PRODUCTS + "/" + productId + "/images", Map.of("mediaAssetId", catalog.uploadImage(),
                "altText", "Lehenga"), admin), 201);
        ok(api.put(PRODUCTS + "/" + productId + "/status", Map.of("status", "ACTIVE"), admin), 200);
        catalog.stock(prefix + "-S", 3, 1);
        catalog.stock(prefix + "-M", 3, 1);

        JsonNode list = ok(api.get("/api/v1/public/catalog/products?type=apparel&category=" + categorySlug, null), 200).json();
        assertThat(list.path("content")).hasSize(1);
        JsonNode card = list.path("content").get(0);
        assertThat(card.path("productType").asText()).isEqualTo("APPAREL");
        assertThat(card.path("sizes")).extracting(JsonNode::asText).containsExactly("S", "M", "XXL");
        assertThat(card.path("colours")).extracting(c -> c.path("name").asText()).containsExactly("Maroon", "Rani Pink");

        assertThat(api.get("/api/v1/public/catalog/products?sizes=xxl&category=" + categorySlug, null).json()
                .path("content")).hasSize(1);
        assertThat(api.get("/api/v1/public/catalog/products?sizes=L&category=" + categorySlug, null).json()
                .path("content")).isEmpty();
        assertThat(api.get("/api/v1/public/catalog/products?colours=rani pink&fabrics=SILK&gender=WOMEN&category="
                + categorySlug, null).json().path("content")).hasSize(1);
        assertThat(api.get("/api/v1/public/catalog/products?type=food&category=" + categorySlug, null).json()
                .path("content")).isEmpty();
        assertThat(api.get("/api/v1/public/catalog/products?type=shoes", null).status()).isEqualTo(400);

        JsonNode filters = ok(api.get("/api/v1/public/catalog/filters?sizes=S&category=" + categorySlug, null), 200).json();
        assertThat(filters.path("sizes")).extracting(s -> s.path("value").asText()).containsExactly("S", "M", "XXL");
        assertThat(filters.path("colours").get(0).path("hex").asText()).startsWith("#");
        assertThat(filters.path("fabrics").get(0).path("value").asText()).isEqualTo("Silk");

        String slug = product.path("slug").asText();
        JsonNode detail = ok(api.get("/api/v1/public/catalog/products/" + slug, null), 200).json();
        assertThat(detail.path("apparel").path("fabricComposition").asText()).isEqualTo("100% silk");
        assertThat(detail.path("variants")).extracting(v -> v.path("size").asText()).contains("S", "M");
    }

    @Test
    void clothingNeedsItsLabelDetailsAndAClothingHsCodeToBePublished() {
        String categoryId = catalog.category(CatalogFixtures.unique("Kurta "), null).path("publicId").asText();
        Map<String, Object> body = lehenga(categoryId, "1905.90");
        body.put("apparel", Map.of("gender", "MEN", "fabric", "Cotton"));
        String productId = ok(api.post(PRODUCTS, body, admin), 201).json().path("publicId").asText();
        String sku = CatalogFixtures.unique("KRT").toUpperCase(Locale.ROOT);
        ok(api.post(PRODUCTS + "/" + productId + "/variants", variant(sku, "L", null, null), admin), 201);
        ok(api.post(PRODUCTS + "/" + productId + "/images", Map.of("mediaAssetId", catalog.uploadImage(),
                "altText", "Kurta"), admin), 201);

        Response notReady = api.put(PRODUCTS + "/" + productId + "/status", Map.of("status", "ACTIVE"), admin);
        assertThat(notReady.status()).isEqualTo(422);
        assertThat(notReady.json().path("fieldErrors").toString())
                .contains("apparel.fabricComposition", "apparel.careInstructions", "ApparelHsCode")
                .doesNotContain("ingredients", "nutrition");

        // Food may not have sizes.
        String food = ok(api.post(PRODUCTS, catalog.productBody("Thekua", categoryId, List.of()), admin), 201).json()
                .path("publicId").asText();
        Map<String, Object> sized = catalog.variantBody(CatalogFixtures.unique("FD").toUpperCase(Locale.ROOT), "500 g", "9.99");
        sized.put("size", "M");
        assertThat(api.post(PRODUCTS + "/" + food + "/variants", sized, admin).status()).isEqualTo(400);
    }

    @Test
    void clothesAreReceivedWithoutAnExpiryDateButFoodIsNot() {
        InventoryFixtures inventory = new InventoryFixtures(api, admin);
        String staff = inventory.staffToken("WAREHOUSE_STAFF");
        String categoryId = catalog.category(CatalogFixtures.unique("Saree "), null).path("publicId").asText();
        String productId = ok(api.post(PRODUCTS, lehenga(categoryId, "6204.42"), admin), 201).json().path("publicId").asText();
        String sku = CatalogFixtures.unique("SAR").toUpperCase(Locale.ROOT);
        String variantId = ok(api.post(PRODUCTS + "/" + productId + "/variants", variant(sku, "Free Size", null, null),
                admin), 201).json().path("variants").get(0).path("publicId").asText();
        String supplier = inventory.supplier();

        JsonNode po = inventory.sentPurchaseOrder(supplier, variantId, 5, "900.00");
        Response receipt = inventory.receive(staff, po, 5, "SAR-1", null);
        assertThat(receipt.status()).as(receipt.raw()).isEqualTo(201);
        JsonNode batch = receipt.json().path("batches").get(0);
        assertThat(batch.path("expiryDate").isNull() || batch.path("expiryDate").isMissingNode()).isTrue();
        inventory.qcPassed(staff, batch.path("publicId").asText());
        assertThat(jdbc.queryForObject("SELECT expiry_date IS NULL FROM stock_batches WHERE public_id = ?", Boolean.class,
                batch.path("publicId").asText())).isTrue();

        String foodCategory = catalog.category(CatalogFixtures.unique("Food "), null).path("publicId").asText();
        String foodSku = CatalogFixtures.unique("FD").toUpperCase(Locale.ROOT);
        JsonNode foodProduct = catalog.activeProduct("Thekua", foodCategory, List.of(), foodSku, "9.99");
        JsonNode foodPo = inventory.sentPurchaseOrder(supplier, foodProduct.path("variants").get(0).path("publicId").asText(),
                5, "100.00");
        Response noExpiry = inventory.receive(staff, foodPo, 5, "FD-1", null);
        assertThat(noExpiry.status()).isEqualTo(400);
        assertThat(noExpiry.raw()).contains("expiryDate");
    }

    private static Map<String, Object> lehenga(String categoryId, String hsCode) {
        Map<String, Object> apparel = new HashMap<>();
        apparel.put("gender", "WOMEN");
        apparel.put("fabric", "Silk");
        apparel.put("fabricComposition", "100% silk");
        apparel.put("workType", "Zari embroidery");
        apparel.put("setContents", "Lehenga, choli, dupatta");
        apparel.put("stitchType", "SEMI_STITCHED");
        apparel.put("careInstructions", "Dry clean only");
        apparel.put("sizeChart", Map.of("unit", "IN", "columns", List.of("Bust", "Waist"), "rows", List.of(
                Map.of("size", "s", "values", List.of("34", "28")), Map.of("size", "M", "values", List.of("36", "30")))));
        Map<String, Object> body = new HashMap<>();
        body.put("name", CatalogFixtures.unique("Banarasi Lehenga "));
        body.put("categoryId", categoryId);
        body.put("productType", "APPAREL");
        body.put("shortDescription", "Wedding lehenga with zari work");
        body.put("description", "A maroon Banarasi silk lehenga for the shaadi season.");
        body.put("hsCode", hsCode);
        body.put("veg", true);
        body.put("ingredients", "should be cleared");
        body.put("tags", List.of("wedding"));
        body.put("apparel", apparel);
        return body;
    }

    private Map<String, Object> variant(String sku, String size, String colour, String colourHex) {
        Map<String, Object> body = catalog.variantBody(sku, null, "89.00");
        body.put("netWeightG", 1200);
        body.put("shippingWeightG", 1400);
        body.put("size", size);
        body.put("colour", colour);
        body.put("colourHex", colourHex);
        return body;
    }

    private static Response ok(Response response, int status) {
        assertThat(response.status()).as(response.raw()).isEqualTo(status);
        return response;
    }
}
