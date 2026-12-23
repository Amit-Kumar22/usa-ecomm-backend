package com.biharibazaar.api.giftcard;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.payment.domain.RefundStatus;
import com.biharibazaar.api.payment.gateway.GatewayCapture;
import com.biharibazaar.api.payment.gateway.GatewayPayment;
import com.biharibazaar.api.payment.gateway.GatewayRefund;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GiftCardIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private String admin;
    private CheckoutFixtures shop;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        JsonNode defaults = api.get("/api/v1/public/gift-cards/options", null).json();
        assertThat(defaults.path("purchaseEnabled").asBoolean()).isFalse();
        assertThat(defaults.path("presetAmounts")).hasSize(3);
        rewards(true);
    }

    @AfterEach
    void switchOff() {
        rewards(false);
        api.put("/api/v1/admin/gift-cards/settings", giftSettings(false), admin);
    }

    @Test
    void staffIssueACardAndTheCustomerRedeemsItIntoStoreCreditOnce() {
        String customer = shop.customer();
        assertThat(api.post("/api/v1/admin/gift-cards", Map.of("amount", "25.00", "sendEmail", true), admin).status())
                .isEqualTo(400);
        clearInvocations(notificationService);
        ApiClient.Response issued = api.post("/api/v1/admin/gift-cards", Map.of("amount", "25.00", "sendEmail", true,
                "recipientEmail", "friend@example.com", "senderName", "Bihari Bazaar", "note", "launch"), admin);
        assertThat(issued.status()).as(issued.raw()).isEqualTo(201);
        String code = issued.json().path("code").asText();
        String cardId = issued.json().path("card").path("giftCardId").asText();
        assertThat(code).matches("[A-Z2-9]{4}(-[A-Z2-9]{4}){3}");
        assertThat(issued.json().path("card").path("codeLast4").asText()).isEqualTo(code.substring(15));
        ArgumentCaptor<NotificationService.GiftCardDelivery> sent = ArgumentCaptor.forClass(NotificationService.GiftCardDelivery.class);
        verify(notificationService).sendGiftCard(any(), sent.capture());
        assertThat(sent.getValue().code()).isEqualTo(code);
        assertThat(sent.getValue().amount()).isEqualTo("$25.00");
        assertThat(jdbc.queryForObject("select count(*) from gift_cards where code_hash like ?", Long.class,
                "%" + code + "%")).isZero();

        assertThat(api.post("/api/v1/me/gift-cards/check", Map.of("code", "NOPE-NOPE-NOPE-NOPE"), customer).status())
                .isEqualTo(400);
        JsonNode check = api.post("/api/v1/me/gift-cards/check", Map.of("code", code.toLowerCase().replace("-", " ")),
                customer).json();
        assertThat(check.path("status").asText()).isEqualTo("ACTIVE");
        assertThat(check.path("amount").path("amountMinor").asLong()).isEqualTo(2500);

        rewards(false);
        assertThat(api.post("/api/v1/me/gift-cards/redeem", Map.of("code", code), customer).status()).isEqualTo(422);
        rewards(true);
        ApiClient.Response redeemed = api.post("/api/v1/me/gift-cards/redeem", Map.of("code", code), customer);
        assertThat(redeemed.status()).as(redeemed.raw()).isEqualTo(200);
        assertThat(redeemed.json().path("storeCreditBalance").path("amountMinor").asLong()).isEqualTo(2500);
        assertThat(api.post("/api/v1/me/gift-cards/redeem", Map.of("code", code), shop.customer()).status())
                .isEqualTo(409);
        JsonNode history = api.get("/api/v1/me/rewards/history?kind=STORE_CREDIT", customer).json().path("content");
        assertThat(history.get(0).path("reason").asText()).isEqualTo("GIFT_CARD");

        JsonNode card = api.get("/api/v1/admin/gift-cards/" + cardId, admin).json();
        assertThat(card.path("status").asText()).isEqualTo("REDEEMED");
        assertThat(card.path("redeemedByUserId").asText()).isEqualTo(api.get("/api/v1/me", customer).json()
                .path("publicId").asText());
        assertThat(api.get("/api/v1/admin/gift-cards?q=friend@example", admin).json().path("content").size())
                .isPositive();
        assertThat(api.post("/api/v1/admin/gift-cards/" + cardId + "/disable", Map.of("reason", "x"), admin).status())
                .isEqualTo(409);

        String other = api.post("/api/v1/admin/gift-cards", Map.of("amount", "5.00", "sendEmail", false), admin)
                .json().path("code").asText();
        String otherId = api.get("/api/v1/admin/gift-cards?q=" + other.substring(15), admin).json().path("content")
                .get(0).path("giftCardId").asText();
        assertThat(api.post("/api/v1/admin/gift-cards/" + otherId + "/disable", Map.of("reason", "lost"), admin)
                .status()).isEqualTo(200);
        assertThat(api.post("/api/v1/me/gift-cards/redeem", Map.of("code", other), customer).status()).isEqualTo(422);
        assertThat(api.post("/api/v1/admin/gift-cards", Map.of("amount", "5.00"), shop.customer()).status())
                .isEqualTo(403);
    }

    @Test
    void aCustomerBuysACardWithPayPalAndItIsEmailedThenRefunded() {
        String buyer = shop.customer();
        Map<String, Object> order = Map.of("amount", "50.00", "recipientEmail", "sister@example.com",
                "recipientName", "Sister", "senderName", "Brother", "message", "Happy Chhath");
        assertThat(api.post("/api/v1/me/gift-cards/purchases", order, buyer).status()).isEqualTo(422);
        assertThat(api.put("/api/v1/admin/gift-cards/settings", giftSettings(true), admin).status()).isEqualTo(200);
        assertThat(api.post("/api/v1/me/gift-cards/purchases", Map.of("amount", "5.00", "recipientEmail",
                "sister@example.com"), buyer).status()).isEqualTo(400);

        when(paymentGateway.createPayment(any(), anyString())).thenAnswer(call -> new GatewayPayment("PP-GC-1",
                GatewayPayment.State.CREATED, "https://paypal.test/approve", null, null, null));
        ApiClient.Response started = api.post("/api/v1/me/gift-cards/purchases", order, buyer);
        assertThat(started.status()).as(started.raw()).isEqualTo(201);
        String purchaseId = started.json().path("purchaseId").asText();
        assertThat(started.json().path("approveUrl").asText()).isEqualTo("https://paypal.test/approve");
        ArgumentCaptor<com.biharibazaar.api.payment.gateway.GatewayOrder> sentOrder =
                ArgumentCaptor.forClass(com.biharibazaar.api.payment.gateway.GatewayOrder.class);
        verify(paymentGateway, atLeastOnce()).createPayment(sentOrder.capture(), anyString());
        assertThat(sentOrder.getValue().address()).isNull();
        assertThat(sentOrder.getValue().returnUrl()).contains("giftCard=" + purchaseId);

        Money total = Money.ofMajor(new java.math.BigDecimal("50.00"), "USD");
        doAnswer(call -> new GatewayPayment("PP-GC-1", GatewayPayment.State.COMPLETED, null, "PAYER", "b@example.com",
                new GatewayCapture("CAP-GC-1", GatewayCapture.State.COMPLETED, total, purchaseId, null)))
                .when(paymentGateway).capturePayment(eq("PP-GC-1"), anyString());
        assertThat(api.post("/api/v1/me/gift-cards/purchases/" + purchaseId + "/capture",
                Map.of("paypalOrderId", "PP-OTHER"), buyer).status()).isEqualTo(404);
        clearInvocations(notificationService);
        ApiClient.Response paid = api.post("/api/v1/me/gift-cards/purchases/" + purchaseId + "/capture",
                Map.of("paypalOrderId", "PP-GC-1"), buyer);
        assertThat(paid.json().path("status").asText()).as(paid.raw()).isEqualTo("PAID");
        ArgumentCaptor<NotificationService.Recipient> to = ArgumentCaptor.forClass(NotificationService.Recipient.class);
        ArgumentCaptor<NotificationService.GiftCardDelivery> card = ArgumentCaptor.forClass(NotificationService.GiftCardDelivery.class);
        verify(notificationService).sendGiftCard(to.capture(), card.capture());
        assertThat(to.getValue().email()).isEqualTo("sister@example.com");
        assertThat(card.getValue().senderName()).isEqualTo("Brother");
        // Again: nothing new is issued.
        api.post("/api/v1/me/gift-cards/purchases/" + purchaseId + "/capture", Map.of("paypalOrderId", "PP-GC-1"), buyer);
        assertThat(jdbc.queryForObject("select count(*) from gift_cards where source = 'PURCHASE' and recipient_email = ?",
                Long.class, "sister@example.com")).isEqualTo(1);
        List<JsonNode> mine = new java.util.ArrayList<>();
        api.get("/api/v1/me/gift-cards/purchases", buyer).json().path("content").forEach(mine::add);
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).path("cardLast4").asText()).isEqualTo(card.getValue().code().substring(15));

        when(paymentGateway.refund(eq("CAP-GC-1"), any(), anyString(), anyString(), anyString()))
                .thenReturn(new GatewayRefund("RF-GC-1", RefundStatus.COMPLETED, total, purchaseId, null));
        ApiClient.Response refunded = api.post("/api/v1/admin/gift-cards/purchases/" + purchaseId + "/refund", null, admin);
        assertThat(refunded.json().path("status").asText()).as(refunded.raw()).isEqualTo("REFUNDED");
        assertThat(api.post("/api/v1/me/gift-cards/redeem", Map.of("code", card.getValue().code()), buyer).status())
                .isEqualTo(422);
    }

    private void rewards(boolean credit) {
        Map<String, Object> s = new HashMap<>(Map.of("pointsEnabled", false, "earnPointsPerDollar", 1,
                "redeemPointsPerDollar", 100, "minRedeemPoints", 100, "maxRedeemPercent", 50,
                "storeCreditEnabled", credit, "referralEnabled", false, "referrerRewardPoints", 500,
                "refereeRewardPoints", 300, "referralMinOrder", "10.00"));
        s.put("restoreOnFullRefund", true);
        ApiClient.Response saved = api.put("/api/v1/admin/rewards/settings", s, admin);
        assertThat(saved.status()).as(saved.raw()).isEqualTo(200);
    }

    private static Map<String, Object> giftSettings(boolean purchase) {
        Map<String, Object> s = new HashMap<>(Map.of("purchaseEnabled", purchase, "minAmount", "10.00",
                "maxAmount", "500.00", "presetAmounts", List.of("25", "50", "100")));
        s.put("validityDays", 365);
        return s;
    }
}
