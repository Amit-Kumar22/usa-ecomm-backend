package com.biharibazaar.api.support;

import com.biharibazaar.api.support.ApiClient.Response;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Builds catalog data through the admin API, exactly as an admin would.
 */
public class CatalogFixtures {

    /** A PNG signature followed by filler bytes; the media service only inspects the signature. */
    public static final byte[] PNG = png();

    private final ApiClient api;
    private final TestRestTemplate restTemplate;
    private final JdbcTemplate jdbc;
    private final String adminToken;

    public CatalogFixtures(ApiClient api, TestRestTemplate restTemplate, JdbcTemplate jdbc, String adminToken) {
        this.api = api;
        this.restTemplate = restTemplate;
        this.jdbc = jdbc;
        this.adminToken = adminToken;
    }

    public static String unique(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    public JsonNode category(String name, String parentId) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("parentId", parentId);
        Response response = api.post("/api/v1/admin/catalog/categories", body, adminToken);
        assertThat(response.status()).as(response.raw()).isEqualTo(201);
        return response.json();
    }

    public String uploadImage() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(adminToken);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(PNG) {
            @Override
            public String getFilename() {
                return "photo.png";
            }
        });
        ResponseEntity<String> response = restTemplate.exchange("/api/v1/admin/media", HttpMethod.POST,
                new HttpEntity<>(form, headers), String.class);
        assertThat(response.getStatusCode().value()).as(response.getBody()).isEqualTo(201);
        return readTree(response.getBody()).path("publicId").asText();
    }

    public Map<String, Object> productBody(String name, String categoryId, List<String> tags) {
        Map<String, Object> nutrition = new HashMap<>();
        nutrition.put("servingSize", "2 pieces (30 g)");
        nutrition.put("servingsPerContainer", "About 8");
        nutrition.put("caloriesKcal", 140);
        nutrition.put("totalFatMg", 6000);
        nutrition.put("saturatedFatMg", 3500);
        nutrition.put("transFatMg", 0);
        nutrition.put("cholesterolMg", 10);
        nutrition.put("sodiumMg", 45);
        nutrition.put("totalCarbohydrateMg", 20000);
        nutrition.put("dietaryFiberMg", 1000);
        nutrition.put("totalSugarsMg", 9000);
        nutrition.put("addedSugarsMg", 8000);
        nutrition.put("proteinMg", 2000);
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("categoryId", categoryId);
        body.put("shortDescription", "Crunchy jaggery-wheat cookies from Bihar");
        body.put("description", "Traditional " + name + " made with whole wheat, jaggery and ghee.");
        body.put("originPlace", "Gaya, Bihar");
        body.put("originStory", "Handmade in Gaya");
        body.put("brand", "Didi Kitchen");
        body.put("veg", true);
        body.put("ingredients", "Whole wheat flour, jaggery, ghee (milk), coconut");
        body.put("nutrition", nutrition);
        body.put("shelfLifeDays", 60);
        body.put("storageInstructions", "Store in a cool, dry place");
        body.put("hsCode", "1905.90");
        body.put("tags", tags);
        body.put("allergens", List.of("WHEAT", "MILK"));
        return body;
    }

    public Map<String, Object> variantBody(String sku, String name, String price) {
        Map<String, Object> body = new HashMap<>();
        body.put("sku", sku);
        body.put("name", name);
        body.put("netWeightG", 500);
        body.put("shippingWeightG", 560);
        body.put("price", price);
        body.put("compareAtPrice", null);
        body.put("costPrice", "180.00");
        body.put("maxQtyPerOrder", 10);
        return body;
    }

    /**
     * Creates and publishes a product with one variant per price (SKU = prefix + index) and one image.
     *
     * @return the admin product JSON after publishing
     */
    public JsonNode activeProduct(String name, String categoryId, List<String> tags, String skuPrefix, String... prices) {
        Response created = api.post("/api/v1/admin/catalog/products", productBody(name, categoryId, tags), adminToken);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        String productId = created.json().path("publicId").asText();
        for (int i = 0; i < prices.length; i++) {
            Response variant = api.post("/api/v1/admin/catalog/products/" + productId + "/variants",
                    variantBody(skuPrefix + "-" + i, (i + 1) * 250 + " g", prices[i]), adminToken);
            assertThat(variant.status()).as(variant.raw()).isEqualTo(201);
        }
        Response image = api.post("/api/v1/admin/catalog/products/" + productId + "/images",
                Map.of("mediaAssetId", uploadImage(), "altText", name), adminToken);
        assertThat(image.status()).as(image.raw()).isEqualTo(201);
        Response published = api.put("/api/v1/admin/catalog/products/" + productId + "/status",
                Map.of("status", "ACTIVE"), adminToken);
        assertThat(published.status()).as(published.raw()).isEqualTo(200);
        return published.json();
    }

    /**
     * Puts sellable stock for a SKU in the origin warehouse as one QC-passed batch expiring in a year.
     * {@code lowStockThreshold} becomes the variant's threshold. Calling it again replaces the stock.
     */
    public void stock(String sku, int onHand, int lowStockThreshold) {
        jdbc.update("""
                DELETE r FROM inventory_reservations r JOIN product_variants v ON v.id = r.variant_id WHERE v.sku = ?""", sku);
        jdbc.update("""
                UPDATE stock_batches b JOIN product_variants v ON v.id = b.variant_id
                SET b.qty_reserved = 0, b.qty_available = 0 WHERE v.sku = ?""", sku);
        jdbc.update("""
                INSERT INTO stock_batches (public_id, warehouse_id, variant_id, batch_no, expiry_date, qty_received,
                                           qty_available, qty_reserved, qty_damaged, unit_cost_minor, qc_status, status,
                                           created_at, updated_at, created_by, updated_by, version)
                VALUES (UUID(), (SELECT id FROM warehouses WHERE code = 'IN-BR-PAT-01'),
                        (SELECT id FROM product_variants WHERE sku = ?), CONCAT('FIX-', UUID_SHORT()),
                        DATE_ADD(CURRENT_DATE, INTERVAL 365 DAY), GREATEST(?, 1), ?, 0, 0, 10000, 'PASSED', 'ACTIVE',
                        UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 'test', 'test', 0)""", sku, onHand, onHand);
        jdbc.update("""
                INSERT INTO variant_inventory_settings (variant_id, low_stock_threshold, updated_at, updated_by)
                VALUES ((SELECT id FROM product_variants WHERE sku = ?), ?, UTC_TIMESTAMP(6), 'test')
                ON DUPLICATE KEY UPDATE low_stock_threshold = VALUES(low_stock_threshold)""", sku, lowStockThreshold);
    }

    public void popularity(String productId, int score) {
        jdbc.update("UPDATE products SET popularity_score = ? WHERE public_id = ?", score, productId);
    }

    private static JsonNode readTree(String json) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().readTree(json);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static byte[] png() {
        byte[] bytes = new byte[256];
        Arrays.fill(bytes, (byte) 7);
        byte[] signature = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(signature, 0, bytes, 0, signature.length);
        return bytes;
    }
}
