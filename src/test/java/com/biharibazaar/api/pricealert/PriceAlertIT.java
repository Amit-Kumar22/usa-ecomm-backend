package com.biharibazaar.api.pricealert;

import com.biharibazaar.api.pricealert.service.PriceAlertService;
import com.biharibazaar.api.sale.service.SaleRunner;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class PriceAlertIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PriceAlertService service;

    @Autowired
    private SaleRunner saleRunner;

    @Test
    void alertsFireOnceWhenASaleLowersThePrice() {
        String admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        CheckoutFixtures shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
        CheckoutFixtures.Item item = shop.item("10.00", 10);
        String anyDrop = shop.customer();
        String bigDrop = shop.customer();

        assertThat(api.post("/api/v1/me/price-alerts", Map.of("variantId", item.variantId()), null).status()).isEqualTo(401);
        assertThat(api.post("/api/v1/me/price-alerts", Map.of("variantId", item.variantId(), "targetPrice", "10.00"),
                anyDrop).status()).isEqualTo(400);
        ApiClient.Response watched = api.post("/api/v1/me/price-alerts", Map.of("variantId", item.variantId()), anyDrop);
        assertThat(watched.status()).as(watched.raw()).isEqualTo(200);
        String alertId = watched.json().path("alertId").asText();
        assertThat(watched.json().path("referencePrice").path("amount").asText()).isEqualTo("10.00");
        api.post("/api/v1/me/price-alerts", Map.of("variantId", item.variantId(), "targetPrice", "5.00"), bigDrop);

        Instant now = Instant.now();
        ApiClient.Response sale = api.post("/api/v1/admin/sales", Map.of("name", "Alert sale", "percentOff", "20",
                "startsAt", now.minusSeconds(60).toString(), "endsAt", now.plusSeconds(86400).toString(),
                "productIds", List.of(item.productId())), admin);
        assertThat(sale.status()).as(sale.raw()).isEqualTo(201);
        saleRunner.runDue(now);

        service.notifyDrops();
        service.notifyDrops();
        verify(notificationService, times(1)).sendPriceDrop(any(), argThat(drop -> drop.alertId().equals(alertId)
                && drop.oldPrice().equals("$10.00") && drop.newPrice().equals("$8.00")));
        verify(notificationService, times(1)).sendPriceDrop(any(), any());

        var mine = api.get("/api/v1/me/price-alerts", anyDrop).json().path("content").get(0);
        assertThat(mine.path("status").asText()).isEqualTo("NOTIFIED");
        assertThat(mine.path("currentPrice").path("amount").asText()).isEqualTo("8.00");
        assertThat(api.get("/api/v1/me/price-alerts", bigDrop).json().path("content").get(0).path("status").asText())
                .isEqualTo("ACTIVE");

        assertThat(api.delete("/api/v1/me/price-alerts/" + alertId, bigDrop).status()).isEqualTo(404);
        assertThat(api.delete("/api/v1/me/price-alerts/" + alertId, anyDrop).status()).isEqualTo(204);
        assertThat(api.get("/api/v1/me/price-alerts", anyDrop).json().path("content")).isEmpty();
    }
}
