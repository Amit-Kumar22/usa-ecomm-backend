package com.biharibazaar.api.returns;

import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.OrderFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;

class ReturnIT extends AbstractIntegrationTest {

    private static final byte[] PDF = "%PDF-1.4\n% return label\n".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    private JdbcTemplate jdbc;

    private String admin;
    private CheckoutFixtures shop;
    private OrderFixtures orders;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
        orders = new OrderFixtures(api, shop, paymentGateway, admin);
        orders.company();
        rewardsCredit(true);
    }

    @AfterEach
    void switchOff() {
        api.put("/api/v1/admin/returns/settings", settings(false), admin);
        rewardsCredit(false);
    }

    @Test
    void aDeliveredItemIsReturnedWithALabelAndRefundedToStoreCredit() throws Exception {
        OrderFixtures.Order order = orders.deliver(orders.ship(orders.pay(orders.order(shop.customer(), shop.item("12.99", 20)))));
        assertThat(api.get("/api/v1/public/returns/policy", null).json().path("enabled").asBoolean()).isFalse();
        JsonNode closed = api.get("/api/v1/me/returns/eligibility?orderId=" + order.id(), order.token()).json();
        assertThat(closed.path("eligible").asBoolean()).isFalse();

        assertThat(api.put("/api/v1/admin/returns/settings", settings(true), admin).status()).isEqualTo(200);
        JsonNode open = api.get("/api/v1/me/returns/eligibility?orderId=" + order.id(), order.token()).json();
        assertThat(open.path("eligible").asBoolean()).as(open.toString()).isTrue();
        String itemId = open.path("items").get(0).path("itemId").asText();
        assertThat(open.path("items").get(0).path("maxQuantity").asInt()).isEqualTo(2);
        assertThat(api.get("/api/v1/me/returns/eligibility?orderId=" + order.id(), shop.customer()).status()).isEqualTo(404);

        assertThat(create(order, itemId, 3, "STORE_CREDIT").status()).isEqualTo(400);
        clearInvocations(notificationService);
        ApiClient.Response created = create(order, itemId, 1, "STORE_CREDIT");
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        JsonNode r = created.json();
        String returnId = r.path("returnId").asText();
        assertThat(r.path("status").asText()).isEqualTo("REQUESTED");
        assertThat(r.path("restockingFee").path("amount").asText()).isEqualTo("1.30");
        assertThat(r.path("returnShippingFee").path("amount").asText()).isEqualTo("5.00");
        BigDecimal value = new BigDecimal(r.path("itemsValue").path("amount").asText());
        assertThat(value).isGreaterThan(new BigDecimal("12.99")).isLessThan(new BigDecimal("16.00"));
        BigDecimal expected = new BigDecimal(r.path("expectedRefund").path("amount").asText());
        assertThat(expected).isEqualByComparingTo(value.subtract(new BigDecimal("6.30")));
        verify(notificationService).sendReturnUpdate(any(), any());
        assertThat(api.get("/api/v1/me/returns/eligibility?orderId=" + order.id(), order.token()).json()
                .path("items").get(0).path("maxQuantity").asInt()).isEqualTo(1);

        assertThat(api.post("/api/v1/admin/returns/" + returnId + "/refund", Map.of(), admin).status()).isEqualTo(409);
        assertThat(api.post("/api/v1/admin/returns/" + returnId + "/approve", Map.of("note", "Pack it well"), admin)
                .json().path("status").asText()).isEqualTo("APPROVED");
        ApiClient.Response labelled = uploadLabel(returnId, PDF);
        assertThat(labelled.status()).as(labelled.raw()).isEqualTo(200);
        assertThat(labelled.json().path("hasLabel").asBoolean()).isTrue();
        assertThat(labelled.json().path("returnTracking").asText()).isEqualTo("RT123");
        assertThat(uploadLabel(returnId, "not a label".getBytes()).status()).isEqualTo(400);
        ResponseEntity<byte[]> label = download("/api/v1/me/returns/" + returnId + "/label", order.token());
        assertThat(label.getBody()).isEqualTo(PDF);
        assertThat(label.getHeaders().getFirst("Content-Type")).isEqualTo("application/pdf");
        assertThat(api.get("/api/v1/me/returns/" + returnId + "/label", shop.customer()).status()).isEqualTo(404);

        assertThat(api.post("/api/v1/me/returns/" + returnId + "/shipped", Map.of("carrier", "USPS"), order.token())
                .json().path("status").asText()).isEqualTo("SHIPPED_BACK");
        assertThat(api.post("/api/v1/me/returns/" + returnId + "/cancel", null, order.token()).status()).isEqualTo(409);
        assertThat(api.post("/api/v1/admin/returns/" + returnId + "/receive", Map.of(), admin).json().path("status")
                .asText()).isEqualTo("RECEIVED");
        clearInvocations(notificationService);
        ApiClient.Response refunded = api.post("/api/v1/admin/returns/" + returnId + "/refund", Map.of(), admin);
        assertThat(refunded.json().path("status").asText()).as(refunded.raw()).isEqualTo("REFUNDED");
        assertThat(new BigDecimal(refunded.json().path("refunded").path("amount").asText())).isEqualByComparingTo(expected);
        assertThat(api.get("/api/v1/me/rewards", order.token()).json().path("storeCreditBalance").path("amountMinor").asLong())
                .isEqualTo(expected.movePointRight(2).longValueExact());
        ArgumentCaptor<NotificationService.ReturnUpdate> update = ArgumentCaptor.forClass(NotificationService.ReturnUpdate.class);
        verify(notificationService, atLeastOnce()).sendReturnUpdate(any(), update.capture());
        assertThat(update.getValue().step()).isEqualTo("REFUNDED");

        // The second unit: asked, then rejected; it can then be asked for again.
        String second = create(order, itemId, 1, null).json().path("returnId").asText();
        assertThat(api.post("/api/v1/admin/returns/" + second + "/reject", Map.of("note", "Opened food"), admin)
                .json().path("status").asText()).isEqualTo("REJECTED");
        assertThat(api.get("/api/v1/me/returns", order.token()).json().path("content")).hasSize(2);
        assertThat(api.get("/api/v1/admin/returns?status=REFUNDED", admin).raw()).contains(returnId);
        assertThat(api.get("/api/v1/me/returns/eligibility?orderId=" + order.id(), order.token()).json()
                .path("items").get(0).path("maxQuantity").asInt()).isEqualTo(1);
    }

    private ApiClient.Response create(OrderFixtures.Order order, String itemId, int quantity, String method) {
        Map<String, Object> body = new HashMap<>(Map.of("orderId", order.id(), "reason", "CHANGED_MIND",
                "items", List.of(Map.of("itemId", itemId, "quantity", quantity))));
        if (method != null) {
            body.put("refundMethod", method);
        }
        return api.post("/api/v1/me/returns", body, order.token());
    }

    private ApiClient.Response uploadLabel(String returnId, byte[] content) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(admin);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return "label.pdf";
            }
        });
        form.add("carrier", "USPS");
        form.add("trackingNumber", "RT123");
        ResponseEntity<String> response = restTemplate.exchange("/api/v1/admin/returns/" + returnId + "/label",
                HttpMethod.POST, new HttpEntity<>(form, headers), String.class);
        return new ApiClient.Response(response, objectMapper.readTree(response.getBody()));
    }

    private ResponseEntity<byte[]> download(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), byte[].class);
    }

    private void rewardsCredit(boolean on) {
        Map<String, Object> s = new HashMap<>(Map.of("pointsEnabled", false, "earnPointsPerDollar", 1,
                "redeemPointsPerDollar", 100, "minRedeemPoints", 100, "maxRedeemPercent", 50,
                "storeCreditEnabled", on, "referralEnabled", false, "referrerRewardPoints", 500,
                "refereeRewardPoints", 300, "referralMinOrder", "10.00"));
        s.put("restoreOnFullRefund", true);
        assertThat(api.put("/api/v1/admin/rewards/settings", s, admin).status()).isEqualTo(200);
    }

    private static Map<String, Object> settings(boolean on) {
        Map<String, Object> s = new HashMap<>(Map.of("enabled", on, "windowDays", 14, "apparelReturnable", true,
                "foodReturnable", true, "customerPaysReturnShipping", true, "returnShippingFee", "5.00",
                "restockingFeePercent", "10", "storeCreditAllowed", true));
        s.put("instructions", "Pack the items in their box.");
        return s;
    }
}
