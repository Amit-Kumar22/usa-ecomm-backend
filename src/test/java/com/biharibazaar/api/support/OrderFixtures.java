package com.biharibazaar.api.support;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.payment.gateway.GatewayCapture;
import com.biharibazaar.api.payment.gateway.GatewayPayment;
import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpMethod;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * Orders taken through checkout, PayPal (mocked), the warehouse and delivery, all through the API.
 * Uses the checkout settings of {@link CheckoutFixtures}: two items at 12.99 cost 73.15 in NJ.
 */
public class OrderFixtures {

    private static final Money TOTAL = Money.ofMinor(7315, "USD");

    private final ApiClient api;
    private final CheckoutFixtures shop;
    private final PaymentGateway paymentGateway;
    private final String adminToken;

    public OrderFixtures(ApiClient api, CheckoutFixtures shop, PaymentGateway paymentGateway, String adminToken) {
        this.api = api;
        this.shop = shop;
        this.paymentGateway = paymentGateway;
        this.adminToken = adminToken;
        when(paymentGateway.createPayment(any(), anyString())).thenAnswer(call -> new GatewayPayment(id("PP"),
                GatewayPayment.State.CREATED, "https://paypal.test/approve", null, null, null));
    }

    public void company() {
        ok(api.put("/api/v1/admin/company-settings", new HashMap<>(Map.ofEntries(
                Map.entry("legalName", "Maa Annapurna Foods"), Map.entry("addressLine1", "Plot 12"),
                Map.entry("city", "Patna"), Map.entry("state", "Bihar"), Map.entry("postalCode", "800013"),
                Map.entry("countryCode", "IN"), Map.entry("phone", "+916122345678"),
                Map.entry("email", "export@example.com"), Map.entry("iec", "0512345678"),
                Map.entry("gstin", "10AABCU9603R1ZX"), Map.entry("fssaiLicenseNo", "10423010000123"),
                Map.entry("fdaRegistrationNo", "12345678901"))), adminToken));
    }

    /**
     * Two units of the item, ordered by the customer with the given token.
     */
    public Order order(String token, CheckoutFixtures.Item item) {
        String addressId = shop.address(token, "NJ", "08817");
        shop.add(token, item, 2);
        ApiClient.Response placed = api.exchange(HttpMethod.POST, "/api/v1/orders", Map.of("addressId", addressId,
                "serviceLevel", "STANDARD", "expectedTotal", "73.15"), token,
                Map.of("Idempotency-Key", UUID.randomUUID().toString()));
        assertThat(placed.status()).as(placed.raw()).isEqualTo(201);
        return new Order(token, placed.json().path("publicId").asText(), placed.json().path("orderNumber").asText(),
                item.sku(), item.productId());
    }

    public Order pay(Order order) {
        return pay(order, TOTAL);
    }

    /** Pays an order whose total is not the standard 73.15. */
    public Order pay(Order order, Money total) {
        String paypalId = ok(api.exchange(HttpMethod.POST, "/api/v1/orders/" + order.id() + "/paypal/create",
                Map.of("platform", "WEB"), order.token(), Map.of("Idempotency-Key", UUID.randomUUID().toString())))
                .json().path("paypalOrderId").asText();
        GatewayPayment result = new GatewayPayment(paypalId, GatewayPayment.State.COMPLETED, null, "PAYER",
                "buyer@example.com", new GatewayCapture(id("CAP"), GatewayCapture.State.COMPLETED, total, order.id(), null));
        doAnswer(call -> result).when(paymentGateway).capturePayment(eq(paypalId), anyString());
        ApiClient.Response captured = api.post("/api/v1/orders/" + order.id() + "/paypal/capture",
                Map.of("paypalOrderId", paypalId), order.token());
        assertThat(captured.json().path("orderStatus").asText()).as(captured.raw()).isEqualTo("PAID");
        return order;
    }

    public Order ship(Order order) {
        work(order, "start-picking", null);
        work(order, "scan", Map.of("code", order.sku(), "quantity", 2));
        work(order, "pack", Map.of("boxName", "Box M", "lengthMm", 300, "widthMm", 200, "heightMm", 150,
                "grossWeightG", 1500));
        ok(api.put("/api/v1/warehouse/orders/" + order.id() + "/prior-notice", Map.of("confirmationNumber", "PN12345678"),
                adminToken));
        String awb = id("AWB");
        work(order, "book", Map.of("provider", "MANUAL", "carrier", "DHL Express", "trackingNumber", awb,
                "trackingUrl", "https://track.example.com/" + awb));
        work(order, "documents", null);
        work(order, "ship", null);
        return order;
    }

    public Order deliver(Order order) {
        track(order, "DELIVERED");
        return order;
    }

    public void track(Order order, String status) {
        ok(api.post("/api/v1/warehouse/shipments/" + shipment(order) + "/tracking",
                Map.of("status", status, "description", "Update " + status), adminToken));
    }

    public String shipment(Order order) {
        JsonNode view = ok(api.get("/api/v1/admin/orders/" + order.id(), adminToken)).json();
        return view.path("shipments").get(0).path("shipmentId").asText();
    }

    private void work(Order order, String step, Object body) {
        ok(api.post("/api/v1/warehouse/orders/" + order.id() + "/" + step, body, adminToken));
    }

    public static String id(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase(Locale.ROOT);
    }

    private static ApiClient.Response ok(ApiClient.Response response) {
        assertThat(response.status()).as(response.raw()).isIn(200, 201);
        return response;
    }

    public record Order(String token, String id, String number, String sku, String productId) {
    }
}
