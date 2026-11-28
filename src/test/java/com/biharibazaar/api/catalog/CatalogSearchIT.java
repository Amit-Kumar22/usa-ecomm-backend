package com.biharibazaar.api.catalog;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.CatalogFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Filters, sorting and full-text search over a small dedicated catalog. Every query is scoped to this
 * class's own category (or unique words) because the database is shared with other tests.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CatalogSearchIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private final String word = CatalogFixtures.unique("zq").toLowerCase();
    private String rootSlug;
    private String childSlug;
    private String thekuaSlug;
    private String sattuSlug;
    private String khajaSlug;
    private String hiddenSlug;

    @BeforeAll
    void createCatalog() {
        setUpApiClient();
        String token = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        CatalogFixtures fixtures = new CatalogFixtures(api, restTemplate, jdbc, token);
        JsonNode root = fixtures.category(CatalogFixtures.unique("Search Root "), null);
        JsonNode child = fixtures.category(CatalogFixtures.unique("Search Child "), root.path("publicId").asText());
        rootSlug = root.path("slug").asText();
        childSlug = child.path("slug").asText();

        JsonNode thekua = fixtures.activeProduct("Gaya Thekua " + word, root.path("publicId").asText(),
                List.of("chhath", "sweets"), CatalogFixtures.unique("S1").toUpperCase(), "12.99", "22.99");
        JsonNode sattu = fixtures.activeProduct("Chana Sattu " + word, child.path("publicId").asText(),
                List.of("protein"), CatalogFixtures.unique("S2").toUpperCase(), "6.49");
        JsonNode khaja = fixtures.activeProduct("Silao Khaja " + word, child.path("publicId").asText(),
                List.of("sweets"), CatalogFixtures.unique("S3").toUpperCase(), "9.99");
        thekuaSlug = thekua.path("slug").asText();
        sattuSlug = sattu.path("slug").asText();
        khajaSlug = khaja.path("slug").asText();

        var hidden = api.post("/api/v1/admin/catalog/products",
                fixtures.productBody("Draft Anarsa " + word, root.path("publicId").asText(), List.of("sweets")), token);
        hiddenSlug = hidden.json().path("slug").asText();

        fixtures.stock(thekua.path("variants").get(0).path("sku").asText(), 40, 5);
        fixtures.popularity(sattu.path("publicId").asText(), 100);
        fixtures.popularity(khaja.path("publicId").asText(), 50);
        jdbc.update("UPDATE products SET veg = FALSE WHERE public_id = ?", khaja.path("publicId").asText());
    }

    @Test
    void categoryFilterIncludesDescendants() {
        assertThat(slugs("category=" + rootSlug)).containsExactlyInAnyOrder(thekuaSlug, sattuSlug, khajaSlug);
        assertThat(slugs("category=" + childSlug)).containsExactlyInAnyOrder(sattuSlug, khajaSlug);
        assertThat(slugs("category=no-such-category")).isEmpty();
    }

    @Test
    void draftsAreNeverListed() {
        assertThat(slugs("category=" + rootSlug)).doesNotContain(hiddenSlug);
        assertThat(api.get("/api/v1/public/catalog/products/" + hiddenSlug, null).status()).isEqualTo(404);
    }

    @Test
    void priceRangeUsesLowestVariantPrice() {
        assertThat(slugs("category=" + rootSlug + "&minPrice=7&maxPrice=13"))
                .containsExactlyInAnyOrder(thekuaSlug, khajaSlug);
        assertThat(slugs("category=" + rootSlug + "&maxPrice=6.49")).containsExactly(sattuSlug);
    }

    @Test
    void tagVegAndStockFilters() {
        assertThat(slugs("category=" + rootSlug + "&tags=sweets")).containsExactlyInAnyOrder(thekuaSlug, khajaSlug);
        assertThat(slugs("category=" + rootSlug + "&tags=protein&tags=chhath")).containsExactlyInAnyOrder(thekuaSlug, sattuSlug);
        assertThat(slugs("category=" + rootSlug + "&veg=false")).containsExactly(khajaSlug);
        assertThat(slugs("category=" + rootSlug + "&inStock=true")).containsExactly(thekuaSlug);
    }

    @Test
    void sorting() {
        assertThat(slugs("category=" + rootSlug + "&sort=price_asc")).containsExactly(sattuSlug, khajaSlug, thekuaSlug);
        assertThat(slugs("category=" + rootSlug + "&sort=price_desc")).containsExactly(thekuaSlug, khajaSlug, sattuSlug);
        assertThat(slugs("category=" + rootSlug + "&sort=popular")).containsExactly(sattuSlug, khajaSlug, thekuaSlug);
        assertThat(slugs("category=" + rootSlug + "&sort=newest").getFirst()).isEqualTo(khajaSlug);
        assertThat(api.get("/api/v1/public/catalog/products?sort=cheapest", null).status()).isEqualTo(400);
    }

    @Test
    void fullTextSearchWithPrefixesAndRelevance() {
        assertThat(slugs("q=" + word)).containsExactlyInAnyOrder(thekuaSlug, sattuSlug, khajaSlug);
        assertThat(slugs("q=thek " + word)).containsExactly(thekuaSlug);
        assertThat(slugs("q=" + word + " protein")).containsExactly(sattuSlug);
        assertThat(slugs("q=" + word + " jaggery")).containsExactlyInAnyOrder(thekuaSlug, sattuSlug, khajaSlug);
        assertThat(slugs("q=" + word + "-\"+*()~<>")).containsExactlyInAnyOrder(thekuaSlug, sattuSlug, khajaSlug);
        assertThat(slugs("q=nothingmatches" + word)).isEmpty();
    }

    @Test
    void paginationReportsTotals() {
        JsonNode page = api.get("/api/v1/public/catalog/products?category=" + rootSlug + "&sort=price_asc&size=2&page=1", null)
                .json();
        assertThat(page.path("totalElements").asLong()).isEqualTo(3);
        assertThat(page.path("totalPages").asInt()).isEqualTo(2);
        assertThat(page.path("content")).hasSize(1);
        assertThat(page.path("content").get(0).path("slug").asText()).isEqualTo(thekuaSlug);
        assertThat(page.path("content").get(0).path("price").path("amount").asText()).isEqualTo("12.99");
        assertThat(page.path("content").get(0).path("variantCount").asInt()).isEqualTo(2);
        assertThat(page.path("content").get(0).path("stockStatus").asText()).isEqualTo("IN_STOCK");
        assertThat(api.get("/api/v1/public/catalog/products?size=101", null).status()).isEqualTo(400);
    }

    @Test
    void relatedProductsPreferSameCategoryAndSharedTags() {
        List<String> related = new ArrayList<>();
        api.get("/api/v1/public/catalog/products/" + sattuSlug + "/related", null).json()
                .forEach(node -> related.add(node.path("slug").asText()));
        assertThat(related).contains(khajaSlug).doesNotContain(sattuSlug, hiddenSlug);
        assertThat(related.indexOf(khajaSlug)).isZero();
    }

    private List<String> slugs(String query) {
        var response = api.get("/api/v1/public/catalog/products?size=50&" + query, null);
        assertThat(response.status()).as(response.raw()).isEqualTo(200);
        List<String> slugs = new ArrayList<>();
        response.json().path("content").forEach(node -> slugs.add(node.path("slug").asText()));
        return slugs;
    }
}
