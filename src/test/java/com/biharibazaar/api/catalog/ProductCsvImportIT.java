package com.biharibazaar.api.catalog;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.CatalogFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class ProductCsvImportIT extends AbstractIntegrationTest {

    private static final String HEADER = "product_slug,product_name,category_slug,status,tags,allergens,ingredients,"
            + "hs_code,shelf_life_days,sku,variant_name,net_weight_g,shipping_weight_g,price_usd,compare_at_usd,cost_inr\n";

    @Autowired
    private JdbcTemplate jdbc;

    private String adminToken;
    private String categorySlug;

    @BeforeEach
    void setUp() {
        adminToken = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        categorySlug = new CatalogFixtures(api, restTemplate, jdbc, adminToken)
                .category(CatalogFixtures.unique("Csv "), null).path("slug").asText();
    }

    @Test
    void validFileCreatesThenUpdatesProductsAndVariants() throws Exception {
        String slug = CatalogFixtures.unique("csv-thekua-");
        String sku1 = CatalogFixtures.unique("CSV").toUpperCase();
        String sku2 = CatalogFixtures.unique("CSV").toUpperCase();
        String csv = HEADER
                + slug + ",Csv Thekua," + categorySlug + ",DRAFT,sweets|Chhath Puja,WHEAT|MILK,\"Wheat, jaggery, ghee\",1905.90,60,"
                + sku1 + ",250 g,250,300,6.99,,90.00\n"
                + slug + ",,,,,,,,," + sku2 + ",500 g,500,560,12.99,15.99,180\n";

        JsonNode dryRun = importCsv(csv, true);
        assertThat(dryRun.path("applied").asBoolean()).isFalse();
        assertThat(dryRun.path("rowsWithErrors").asInt()).as(dryRun.toString()).isZero();
        assertThat(dryRun.path("variantsCreated").asInt()).isEqualTo(2);
        assertThat(count(slug)).isZero();

        JsonNode applied = importCsv(csv, false);
        assertThat(applied.path("applied").asBoolean()).as(applied.toString()).isTrue();
        assertThat(applied.path("productsCreated").asInt()).isEqualTo(1);
        assertThat(count(slug)).isEqualTo(1);

        String update = HEADER + slug + ",Csv Thekua Renamed," + categorySlug + ",,,,,,," + sku1 + ",250 g,250,300,7.49,,95\n";
        JsonNode updated = importCsv(update, false);
        assertThat(updated.path("productsUpdated").asInt()).isEqualTo(1);
        assertThat(updated.path("variantsUpdated").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT price_amount_minor FROM product_variants WHERE sku = ?", Long.class, sku1))
                .isEqualTo(749);
        assertThat(jdbc.queryForObject("SELECT name FROM products WHERE slug = ?", String.class, slug))
                .isEqualTo("Csv Thekua Renamed");
    }

    @Test
    void invalidRowsAreReportedAndNothingIsSaved() throws Exception {
        String good = CatalogFixtures.unique("csv-good-");
        String bad = CatalogFixtures.unique("csv-bad-");
        String sku = CatalogFixtures.unique("CSV").toUpperCase();
        String csv = HEADER
                + good + ",Good Product," + categorySlug + ",,,,,,," + sku + ",250 g,250,300,6.99,,\n"
                + bad + ",Bad Product,no-such-category,,,,,,," + CatalogFixtures.unique("CSV").toUpperCase() + ",250 g,250,300,6.99,,\n"
                + good + ",Good Product," + categorySlug + ",,,,,,," + sku + ",500 g,500,560,abc,,\n"
                + CatalogFixtures.unique("csv-weight-") + ",Weight," + categorySlug + ",,,PEANUT,,,," + CatalogFixtures.unique("CSV").toUpperCase()
                + ",1 kg,1000,900,9.99,8.99,\n";

        JsonNode report = importCsv(csv, false);
        assertThat(report.path("applied").asBoolean()).isFalse();
        assertThat(report.path("rowsWithErrors").asInt()).isEqualTo(3);
        String errors = report.path("errors").toString();
        assertThat(errors).contains("\"row\":3", "category_slug 'no-such-category' does not exist");
        assertThat(errors).contains("\"row\":4", "appears more than once", "price_usd: 'abc' is not a number");
        assertThat(errors).contains("\"row\":5", "unknown allergen 'PEANUT'");
        assertThat(count(good)).isZero();
    }

    @Test
    void publishingThroughCsvAppliesPublishRules() throws Exception {
        String slug = CatalogFixtures.unique("csv-active-");
        String csv = HEADER + slug + ",No Images," + categorySlug + ",ACTIVE,,,Wheat,190590,60,"
                + CatalogFixtures.unique("CSV").toUpperCase() + ",250 g,250,300,6.99,,\n";

        JsonNode report = importCsv(csv, false);
        assertThat(report.path("applied").asBoolean()).isFalse();
        assertThat(report.path("errors").toString()).contains("images: At least one image is required", "nutrition");
    }

    @Test
    void headerIsValidated() throws Exception {
        ResponseEntity<String> response = upload("product_slug,colour\nx,red\n", false);
        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).contains("Missing columns", "Unknown columns: colour");
    }

    @Test
    void exportRoundTripsAndNeutralisesFormulas() throws Exception {
        String slug = CatalogFixtures.unique("csv-export-");
        String sku = CatalogFixtures.unique("CSV").toUpperCase();
        String csv = HEADER + slug + ",\"=HYPERLINK(\"\"x\"\")\"," + categorySlug + ",,,,,,," + sku + ",250 g,250,300,6.99,,50\n";
        assertThat(importCsv(csv, false).path("applied").asBoolean()).isTrue();

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(adminToken);
        ResponseEntity<byte[]> export = restTemplate.exchange("/api/v1/admin/catalog/products/export", HttpMethod.GET,
                new HttpEntity<>(headers), byte[].class);
        assertThat(export.getStatusCode().value()).isEqualTo(200);
        assertThat(export.getHeaders().getContentDisposition().getFilename()).startsWith("products-").endsWith(".csv");
        String body = new String(export.getBody(), StandardCharsets.UTF_8);
        assertThat(body).startsWith("﻿product_slug,product_name");
        String row = body.lines().filter(line -> line.startsWith(slug + ",")).findFirst().orElseThrow();
        assertThat(row).contains("'=HYPERLINK", sku, "6.99", "50.00");

        JsonNode reimport = importCsv(body, true);
        assertThat(reimport.path("rowsWithErrors").asInt()).as(reimport.toString()).isZero();
        assertThat(reimport.path("productsCreated").asInt()).isZero();
    }

    private JsonNode importCsv(String csv, boolean dryRun) throws Exception {
        ResponseEntity<String> response = upload(csv, dryRun);
        assertThat(response.getStatusCode().value()).as(response.getBody()).isEqualTo(200);
        return objectMapper.readTree(response.getBody());
    }

    private ResponseEntity<String> upload(String csv, boolean dryRun) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(adminToken);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(csv.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return "products.csv";
            }
        });
        return restTemplate.exchange("/api/v1/admin/catalog/products/import?dryRun=" + dryRun, HttpMethod.POST,
                new HttpEntity<>(form, headers), String.class);
    }

    private int count(String slug) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM products WHERE slug = ?", Integer.class, slug);
    }
}
