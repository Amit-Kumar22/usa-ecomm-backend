package com.biharibazaar.api.order;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DeliveryQuoteIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void productPageShowsFeesAndArrivalDatesPerServiceLevel() {
        String admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        CheckoutFixtures shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
        CheckoutFixtures.Item item = shop.item("12.99", 10);

        ApiClient.Response quote = api.get("/api/v1/public/delivery-quote?variantId=" + item.variantId()
                + "&quantity=2&state=nj&zip=08817", null);
        assertThat(quote.status()).as(quote.raw()).isEqualTo(200);
        assertThat(quote.json().path("state").asText()).isEqualTo("NJ");
        JsonNode standard = quote.json().path("options").get(0);
        // Same parcel as the checkout test: 2 x 560 g + 250 g box = 1370 g.
        assertThat(standard.path("serviceLevel").asText()).isEqualTo("STANDARD");
        assertThat(standard.path("fee").path("amount").asText()).isEqualTo("35.50");
        assertThat(standard.path("label").asText()).isEqualTo("7–12 business days");
        LocalDate from = LocalDate.parse(standard.path("arrivesFrom").asText());
        LocalDate by = LocalDate.parse(standard.path("arrivesBy").asText());
        assertThat(from).isAfter(LocalDate.now().plusDays(6));
        assertThat(by).isAfter(from);
        assertThat(quote.json().path("options").get(1).path("serviceLevel").asText()).isEqualTo("EXPRESS");

        assertThat(api.get("/api/v1/public/delivery-quote?variantId=" + item.variantId() + "&state=PR", null).json()
                .path("options")).isEmpty();
        assertThat(api.get("/api/v1/public/delivery-quote?variantId=" + item.variantId() + "&state=NJX", null).status())
                .isEqualTo(400);
        assertThat(api.get("/api/v1/public/delivery-quote?variantId=nope&state=NJ", null).status()).isEqualTo(404);
    }

    @Test
    void faqAndSizeGuidePagesCanBePublished() {
        String admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        for (String slug : new String[]{"faq", "size-guide", "returns-and-exchanges", "contact"}) {
            ApiClient.Response saved = api.put("/api/v1/admin/pages/" + slug, Map.of("title", "Page " + slug,
                    "body", "## Hello\n\nText.", "published", true), admin);
            assertThat(saved.status()).as(saved.raw()).isEqualTo(200);
            assertThat(api.get("/api/v1/public/pages/" + slug, null).status()).isEqualTo(200);
        }
    }
}
