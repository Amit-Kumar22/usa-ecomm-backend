package com.biharibazaar.api.catalog;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.ApiClient.Response;
import com.biharibazaar.api.support.CatalogFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogAdminFlowIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private String adminToken;
    private CatalogFixtures fixtures;

    @BeforeEach
    void setUp() {
        adminToken = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        fixtures = new CatalogFixtures(api, restTemplate, jdbc, adminToken);
    }

    @Test
    void adminBuildsFullProductAndStorefrontShowsIt() {
        String root = fixtures.category(CatalogFixtures.unique("Bihari Sweets "), null).path("publicId").asText();
        JsonNode child = fixtures.category(CatalogFixtures.unique("Thekua "), root);

        Map<String, Object> body = fixtures.productBody("ठेकुआ Gaya Special", child.path("publicId").asText(),
                List.of("Chhath Puja", "sweets"));
        Response created = api.post("/api/v1/admin/catalog/products", body, adminToken);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        assertThat(created.json().path("status").asText()).isEqualTo("DRAFT");
        assertThat(created.json().path("slug").asText()).startsWith("thekua-gaya-special");
        assertThat(created.json().path("hsCode").asText()).isEqualTo("190590");
        assertThat(created.json().path("tags").toString()).contains("chhath-puja");
        String productId = created.json().path("publicId").asText();
        String slug = created.json().path("slug").asText();

        Response notReady = api.put("/api/v1/admin/catalog/products/" + productId + "/status", Map.of("status", "ACTIVE"),
                adminToken);
        assertThat(notReady.status()).isEqualTo(422);
        assertThat(notReady.errorCode()).isEqualTo("PRODUCT_NOT_PUBLISHABLE");
        assertThat(notReady.json().path("fieldErrors").toString()).contains("variants", "images");

        String sku = CatalogFixtures.unique("THK").toUpperCase();
        Map<String, Object> variant = fixtures.variantBody(sku, "500 g", "12.99");
        variant.put("compareAtPrice", "15.99");
        Response withVariant = api.post("/api/v1/admin/catalog/products/" + productId + "/variants", variant, adminToken);
        assertThat(withVariant.status()).as(withVariant.raw()).isEqualTo(201);
        JsonNode adminVariant = withVariant.json().path("variants").get(0);
        assertThat(adminVariant.path("price").path("amountMinor").asLong()).isEqualTo(1299);
        assertThat(adminVariant.path("costPrice").path("currency").asText()).isEqualTo("INR");

        String assetId = fixtures.uploadImage();
        Response withImage = api.post("/api/v1/admin/catalog/products/" + productId + "/images",
                Map.of("mediaAssetId", assetId, "altText", "Thekua pack"), adminToken);
        assertThat(withImage.status()).isEqualTo(201);
        assertThat(withImage.json().path("images").get(0).path("url").asText()).startsWith("http://localhost/media/images/");

        Response published = api.put("/api/v1/admin/catalog/products/" + productId + "/status", Map.of("status", "ACTIVE"),
                adminToken);
        assertThat(published.status()).as(published.raw()).isEqualTo(200);
        assertThat(published.json().path("publishedAt").isNull()).isFalse();

        Response detail = api.get("/api/v1/public/catalog/products/" + slug, null);
        assertThat(detail.status()).as(detail.raw()).isEqualTo(200);
        JsonNode product = detail.json();
        assertThat(product.path("name").asText()).isEqualTo("ठेकुआ Gaya Special");
        assertThat(product.path("allergens").toString()).contains("WHEAT", "MILK");
        assertThat(product.path("nutrition").path("caloriesKcal").asInt()).isEqualTo(140);
        assertThat(product.path("countryOfOrigin").asText()).isEqualTo("IN");
        assertThat(product.path("breadcrumbs")).hasSize(2);
        assertThat(product.path("variants").get(0).path("compareAtPrice").path("amount").asText()).isEqualTo("15.99");
        assertThat(product.path("stockStatus").asText()).isEqualTo("OUT_OF_STOCK");
        assertThat(detail.entity().getBody()).doesNotContain("costPrice", "cost_amount", "hsCode", "180.00");

        fixtures.stock(sku, 3, 5);
        assertThat(api.get("/api/v1/public/catalog/products/" + slug, null).json().path("stockStatus").asText())
                .isEqualTo("LOW_STOCK");
        fixtures.stock(sku, 50, 5);
        assertThat(api.get("/api/v1/public/catalog/products/" + slug, null).json()
                .path("variants").get(0).path("stockStatus").asText()).isEqualTo("IN_STOCK");

        Map<String, Object> renamed = fixtures.productBody("Gaya Thekua Deluxe", child.path("publicId").asText(), List.of("sweets"));
        renamed.put("slug", slug);
        assertThat(api.put("/api/v1/admin/catalog/products/" + productId, renamed, adminToken).status()).isEqualTo(200);
        assertThat(api.get("/api/v1/public/catalog/products/" + slug, null).json().path("name").asText())
                .isEqualTo("Gaya Thekua Deluxe");

        JsonNode tree = api.get("/api/v1/public/catalog/categories", null).json();
        assertThat(tree.toString()).contains(child.path("slug").asText());

        assertThat(api.put("/api/v1/admin/catalog/products/" + productId + "/status", Map.of("status", "ARCHIVED"),
                adminToken).status()).isEqualTo(200);
        assertThat(api.get("/api/v1/public/catalog/products/" + slug, null).status()).isEqualTo(404);
    }

    @Test
    void slugsAreUniqueAndValidated() {
        String categoryId = fixtures.category(CatalogFixtures.unique("Slugs "), null).path("publicId").asText();
        String name = CatalogFixtures.unique("Sattu Drink ");
        Response first = api.post("/api/v1/admin/catalog/products", fixtures.productBody(name, categoryId, List.of()), adminToken);
        Response second = api.post("/api/v1/admin/catalog/products", fixtures.productBody(name, categoryId, List.of()), adminToken);
        assertThat(second.json().path("slug").asText()).isEqualTo(first.json().path("slug").asText() + "-2");

        Map<String, Object> taken = fixtures.productBody("Other", categoryId, List.of());
        taken.put("slug", first.json().path("slug").asText());
        Response conflict = api.post("/api/v1/admin/catalog/products", taken, adminToken);
        assertThat(conflict.status()).isEqualTo(409);
        assertThat(conflict.errorCode()).isEqualTo("SLUG_ALREADY_EXISTS");

        Map<String, Object> invalid = fixtures.productBody("Other", categoryId, List.of());
        invalid.put("slug", "Bad Slug!");
        assertThat(api.post("/api/v1/admin/catalog/products", invalid, adminToken).status()).isEqualTo(400);
    }

    @Test
    void variantRulesAreEnforced() {
        String categoryId = fixtures.category(CatalogFixtures.unique("Rules "), null).path("publicId").asText();
        String productId = api.post("/api/v1/admin/catalog/products",
                fixtures.productBody(CatalogFixtures.unique("Makhana "), categoryId, List.of()), adminToken)
                .json().path("publicId").asText();
        String sku = CatalogFixtures.unique("MKH").toUpperCase();
        assertThat(api.post("/api/v1/admin/catalog/products/" + productId + "/variants",
                fixtures.variantBody(sku, "250 g", "9.99"), adminToken).status()).isEqualTo(201);

        Response duplicate = api.post("/api/v1/admin/catalog/products/" + productId + "/variants",
                fixtures.variantBody(sku.toLowerCase(), "500 g", "14.99"), adminToken);
        assertThat(duplicate.status()).isEqualTo(409);
        assertThat(duplicate.errorCode()).isEqualTo("SKU_ALREADY_EXISTS");

        Map<String, Object> badCompare = fixtures.variantBody(CatalogFixtures.unique("MKH").toUpperCase(), "1 kg", "20.00");
        badCompare.put("compareAtPrice", "19.00");
        Response compare = api.post("/api/v1/admin/catalog/products/" + productId + "/variants", badCompare, adminToken);
        assertThat(compare.status()).isEqualTo(400);
        assertThat(compare.json().path("fieldErrors").get(0).path("field").asText()).isEqualTo("compareAtPrice");

        Map<String, Object> badWeight = fixtures.variantBody(CatalogFixtures.unique("MKH").toUpperCase(), "1 kg", "20.00");
        badWeight.put("shippingWeightG", 100);
        assertThat(api.post("/api/v1/admin/catalog/products/" + productId + "/variants", badWeight, adminToken).status())
                .isEqualTo(400);
    }

    @Test
    void categoryDeletionAndCyclesAreGuarded() {
        JsonNode parent = fixtures.category(CatalogFixtures.unique("Parent "), null);
        JsonNode child = fixtures.category(CatalogFixtures.unique("Child "), parent.path("publicId").asText());

        Response cycle = api.put("/api/v1/admin/catalog/categories/" + parent.path("publicId").asText(),
                Map.of("name", parent.path("name").asText(), "parentId", child.path("publicId").asText()), adminToken);
        assertThat(cycle.status()).isEqualTo(400);

        Response notEmpty = api.delete("/api/v1/admin/catalog/categories/" + parent.path("publicId").asText(), adminToken);
        assertThat(notEmpty.status()).isEqualTo(409);
        assertThat(notEmpty.errorCode()).isEqualTo("CATEGORY_NOT_EMPTY");

        assertThat(api.delete("/api/v1/admin/catalog/categories/" + child.path("publicId").asText(), adminToken).status())
                .isEqualTo(204);
        assertThat(api.delete("/api/v1/admin/catalog/categories/" + parent.path("publicId").asText(), adminToken).status())
                .isEqualTo(204);
    }

    @Test
    void mediaRejectsNonImages() {
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.setBearerAuth(adminToken);
        headers.setContentType(org.springframework.http.MediaType.MULTIPART_FORM_DATA);
        org.springframework.util.LinkedMultiValueMap<String, Object> form = new org.springframework.util.LinkedMultiValueMap<>();
        form.add("file", new org.springframework.core.io.ByteArrayResource("<?php echo 1; ?>".getBytes()) {
            @Override
            public String getFilename() {
                return "evil.png";
            }
        });
        var response = restTemplate.exchange("/api/v1/admin/media", org.springframework.http.HttpMethod.POST,
                new org.springframework.http.HttpEntity<>(form, headers), String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).contains("JPEG, PNG or WebP");
    }

    @Test
    void presignedLocalUploadRoundTrip() throws Exception {
        Response presigned = api.post("/api/v1/admin/media/presigned-uploads",
                Map.of("contentType", "image/png", "sizeBytes", CatalogFixtures.PNG.length, "filename", "a.png"), adminToken);
        assertThat(presigned.status()).as(presigned.raw()).isEqualTo(201);
        String assetId = presigned.json().path("assetId").asText();

        Response early = api.post("/api/v1/admin/media/" + assetId + "/complete", null, adminToken);
        assertThat(early.status()).isEqualTo(422);
        assertThat(early.errorCode()).isEqualTo("MEDIA_NOT_READY");

        java.net.URI uploadUri = java.net.URI.create(presigned.json().path("uploadUrl").asText());
        String pathAndQuery = uploadUri.getRawPath() + "?" + uploadUri.getRawQuery();
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.IMAGE_PNG);
        var put = restTemplate.exchange(java.net.URI.create(restTemplate.getRootUri() + pathAndQuery),
                org.springframework.http.HttpMethod.PUT,
                new org.springframework.http.HttpEntity<>(CatalogFixtures.PNG, headers), String.class);
        assertThat(put.getStatusCode().value()).as(put.getBody()).isEqualTo(200);

        Response tampered = api.exchange(org.springframework.http.HttpMethod.PUT,
                pathAndQuery.replace("signature=", "signature=0"), null, null);
        assertThat(tampered.status()).isEqualTo(403);

        Response completed = api.post("/api/v1/admin/media/" + assetId + "/complete", null, adminToken);
        assertThat(completed.status()).isEqualTo(200);
        assertThat(completed.json().path("status").asText()).isEqualTo("READY");
    }

    @Test
    void catalogAdminRequiresAdminRole() {
        Response anonymous = api.get("/api/v1/admin/catalog/products", null);
        assertThat(anonymous.status()).isEqualTo(401);

        String customer = api.registerVerified(ApiClient.uniqueEmail("shopper")).accessToken();
        assertThat(api.get("/api/v1/admin/catalog/products", customer).status()).isEqualTo(403);
        assertThat(api.post("/api/v1/admin/catalog/categories", Map.of("name", "X"), customer).status()).isEqualTo(403);
        assertThat(api.post("/api/v1/admin/media/presigned-uploads",
                Map.of("contentType", "image/png", "sizeBytes", 10), customer).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/admin/catalog/products/export", customer).status()).isEqualTo(403);

        String supportEmail = ApiClient.uniqueEmail("support");
        api.post("/api/v1/admin/users", Map.of("email", supportEmail, "fullName", "Support", "roles", List.of("SUPPORT")),
                adminToken);
        api.post("/api/v1/auth/reset-password", Map.of("token", api.capturedStaffInviteToken(supportEmail),
                "newPassword", "Support!Pass1"));
        String support = api.login(supportEmail, "Support!Pass1").accessToken();
        assertThat(api.get("/api/v1/admin/catalog/products", support).status()).isEqualTo(403);

        assertThat(api.get("/api/v1/public/catalog/categories", null).status()).isEqualTo(200);
        assertThat(api.get("/api/v1/public/catalog/home", null).status()).isEqualTo(200);
    }

    @Test
    void homeFeedShowsLiveBannersAndHomeCollections() {
        String categoryId = fixtures.category(CatalogFixtures.unique("Home "), null).path("publicId").asText();
        JsonNode product = fixtures.activeProduct(CatalogFixtures.unique("Tilkut "), categoryId, List.of("winter"),
                CatalogFixtures.unique("TLK").toUpperCase(), "7.49");

        String collectionSlug = CatalogFixtures.unique("chhath-special-");
        Response collection = api.post("/api/v1/admin/catalog/collections",
                Map.of("name", "Chhath Special", "slug", collectionSlug, "showOnHome", true), adminToken);
        assertThat(collection.status()).as(collection.raw()).isEqualTo(201);
        String collectionId = collection.json().path("publicId").asText();
        assertThat(api.put("/api/v1/admin/catalog/collections/" + collectionId + "/products",
                Map.of("productIds", List.of(product.path("publicId").asText())), adminToken).status()).isEqualTo(200);

        Response banner = api.post("/api/v1/admin/catalog/banners", Map.of("title", "Chhath Puja", "imageAssetId",
                fixtures.uploadImage(), "placement", "HOME_HERO", "linkType", "COLLECTION", "linkTarget", collectionSlug),
                adminToken);
        assertThat(banner.status()).as(banner.raw()).isEqualTo(201);
        Response expired = api.post("/api/v1/admin/catalog/banners", Map.of("title", "Old sale", "imageAssetId",
                fixtures.uploadImage(), "placement", "HOME_HERO", "linkType", "NONE",
                "startsAt", "2020-01-01T00:00:00Z", "endsAt", "2020-02-01T00:00:00Z"), adminToken);
        assertThat(expired.json().path("live").asBoolean()).isFalse();

        Response badLink = api.post("/api/v1/admin/catalog/banners", Map.of("title", "Bad", "imageAssetId",
                fixtures.uploadImage(), "placement", "HOME_HERO", "linkType", "URL", "linkTarget", "javascript:alert(1)"),
                adminToken);
        assertThat(badLink.status()).isEqualTo(400);

        JsonNode home = api.get("/api/v1/public/catalog/home", null).json();
        assertThat(home.path("heroBanners").toString()).contains("Chhath Puja").doesNotContain("Old sale");
        assertThat(home.path("collections").toString()).contains(collectionSlug, product.path("slug").asText());

        JsonNode inCollection = api.get("/api/v1/public/catalog/products?collection=" + collectionSlug, null).json();
        assertThat(inCollection.path("totalElements").asLong()).isEqualTo(1);
    }
}
