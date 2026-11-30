package com.biharibazaar.api.payment;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.payment.config.PaymentProperties;
import com.biharibazaar.api.payment.domain.RefundStatus;
import com.biharibazaar.api.payment.gateway.GatewayCapture;
import com.biharibazaar.api.payment.gateway.GatewayEvent;
import com.biharibazaar.api.payment.gateway.GatewayOrder;
import com.biharibazaar.api.payment.gateway.GatewayPayment;
import com.biharibazaar.api.payment.gateway.GatewayRefund;
import com.biharibazaar.api.payment.gateway.PaymentGatewayException;
import com.biharibazaar.api.payment.gateway.paypal.PayPalPaymentGateway;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PayPalPaymentGatewayTest {

    private static final String BASE = "https://api-m.sandbox.paypal.com";
    private static final String TOKEN_URL = BASE + "/v1/oauth2/token";
    private static final String ORDER_URL = BASE + "/v2/checkout/orders/PP-1";
    private static final String VERIFY_URL = BASE + "/v1/notifications/verify-webhook-signature";
    private static final Map<String, String> SIGNATURE = Map.of("paypal-transmission-id", "t-1",
            "paypal-transmission-time", "2026-11-30T10:00:00Z", "paypal-transmission-sig", "sig==",
            "paypal-cert-url", "https://api.paypal.com/cert", "paypal-auth-algo", "SHA256withRSA");

    private final ObjectMapper json = Jackson2ObjectMapperBuilder.json().build();
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-11-30T10:00:00Z"));
    private final RestClient.Builder http = RestClient.builder().baseUrl(BASE);
    private final MockRestServiceServer paypal = MockRestServiceServer.bindTo(http).build();
    private final PayPalPaymentGateway gateway = new PayPalPaymentGateway(http.build(), properties("client", "secret"), json,
            clock());

    // ---------------------------------------------------------------- token

    @Test
    void tokenIsReusedAndRenewedShortlyBeforeItExpires() {
        expectToken("token-1", 600);
        expectGet("token-1");
        expectGet("token-1");
        expectToken("token-2", 600);
        expectGet("token-2");

        gateway.getPaymentStatus("PP-1");
        now.set(now.get().plusSeconds(539));
        gateway.getPaymentStatus("PP-1");
        now.set(now.get().plusSeconds(1));
        gateway.getPaymentStatus("PP-1");
        paypal.verify();
    }

    @Test
    void manyThreadsShareOneTokenRequest() throws Exception {
        AtomicInteger tokenCalls = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ExecutorService serverThreads = Executors.newFixedThreadPool(8);
        server.setExecutor(serverThreads);
        server.createContext("/v1/oauth2/token", exchange -> {
            tokenCalls.incrementAndGet();
            answer(exchange, "{\"access_token\":\"shared\",\"expires_in\":600}");
        });
        server.createContext("/v2/", exchange -> answer(exchange, order("CREATED", "")));
        server.start();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            PayPalPaymentGateway real = new PayPalPaymentGateway(
                    RestClient.create("http://127.0.0.1:" + server.getAddress().getPort()),
                    properties("client", "secret"), json, clock());
            List<Callable<GatewayPayment>> calls = new ArrayList<>();
            for (int i = 0; i < 16; i++) {
                calls.add(() -> real.getPaymentStatus("PP-1"));
            }
            for (Future<GatewayPayment> result : pool.invokeAll(calls)) {
                assertThat(result.get().gatewayOrderId()).isEqualTo("PP-1");
            }
        } finally {
            pool.shutdownNow();
            server.stop(0);
            serverThreads.shutdownNow();
        }
        assertThat(tokenCalls).hasValue(1);
    }

    @Test
    void aRefusedTokenIsForgottenAndTheCallIsNotRepeated() {
        expectToken("old", 600);
        paypal.expect(requestTo(ORDER_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        expectToken("new", 600);
        expectGet("new");

        assertKind(() -> gateway.getPaymentStatus("PP-1"), PaymentGatewayException.Kind.UNAVAILABLE);
        gateway.getPaymentStatus("PP-1");
        paypal.verify();
    }

    @Test
    void missingCredentialsMakeNoCall() {
        PayPalPaymentGateway unconfigured = new PayPalPaymentGateway(http.build(), properties("", ""), json, clock());
        assertKind(() -> unconfigured.getPaymentStatus("PP-1"), PaymentGatewayException.Kind.NOT_CONFIGURED);
        paypal.verify();
    }

    // ---------------------------------------------------------------- create

    @Test
    void createSendsTheFullOrderAndReturnsTheApprovalLink() {
        expectToken("token", 600);
        paypal.expect(requestTo(BASE + "/v2/checkout/orders"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("PayPal-Request-Id", "request-1"))
                .andExpect(header("Authorization", "Bearer token"))
                .andExpect(content().json("""
                        {"intent":"CAPTURE","purchase_units":[{"reference_id":"order-1","custom_id":"order-1",
                          "invoice_id":"ORD-2026-000001",
                          "amount":{"currency_code":"USD","value":"73.15","breakdown":{
                            "item_total":{"currency_code":"USD","value":"25.98"},
                            "shipping":{"currency_code":"USD","value":"35.50"},
                            "handling":{"currency_code":"USD","value":"0.00"},
                            "tax_total":{"currency_code":"USD","value":"11.67"},
                            "discount":{"currency_code":"USD","value":"0.00"}}},
                          "items":[
                            {"name":"Thekua (500 g)","sku":"THK","quantity":"1","unit_amount":{"currency_code":"USD","value":"12.99"},
                             "tax":{"currency_code":"USD","value":"5.83"},"category":"PHYSICAL_GOODS"},
                            {"name":"Thekua (500 g)","sku":"THK","quantity":"1","unit_amount":{"currency_code":"USD","value":"12.99"},
                             "tax":{"currency_code":"USD","value":"5.84"},"category":"PHYSICAL_GOODS"}],
                          "shipping":{"type":"SHIPPING","name":{"full_name":"Asha Kumari"},"address":{
                            "address_line_1":"12 Main Street","admin_area_2":"Edison","admin_area_1":"NJ",
                            "postal_code":"08817","country_code":"US"}}}],
                         "payment_source":{"paypal":{"experience_context":{"brand_name":"Bihari Bazaar",
                           "shipping_preference":"SET_PROVIDED_ADDRESS","user_action":"PAY_NOW",
                           "return_url":"https://shop/return","cancel_url":"https://shop/cancel"}}}}""", JsonCompareMode.STRICT))
                .andRespond(withSuccess("""
                        {"id":"PP-1","status":"PAYER_ACTION_REQUIRED","links":[{"href":"https://self","rel":"self"},
                         {"href":"https://www.sandbox.paypal.com/checkoutnow?token=PP-1","rel":"payer-action"}]}""",
                        MediaType.APPLICATION_JSON));

        GatewayPayment payment = gateway.createPayment(gatewayOrder(List.of(
                new GatewayOrder.Item("Thekua (500 g)", "THK", 2, usd(1299), usd(2598))), 0, 3550, 0, 1167), "request-1");

        assertThat(payment.state()).isEqualTo(GatewayPayment.State.CREATED);
        assertThat(payment.approveUrl()).endsWith("token=PP-1");
        paypal.verify();
    }

    @Test
    void randomOrdersAlwaysFollowPayPalsTotalRules() throws Exception {
        Random random = new Random(6);
        for (int run = 0; run < 300; run++) {
            List<GatewayOrder.Item> items = new ArrayList<>();
            long goods = 0;
            for (int i = 0; i < 1 + random.nextInt(8); i++) {
                int quantity = 1 + random.nextInt(12);
                long unit = 1 + random.nextInt(5_000);
                goods += unit * quantity;
                items.add(new GatewayOrder.Item("Item " + i + "x".repeat(random.nextInt(200)), "S" + i, quantity, usd(unit),
                        usd(random.nextInt((int) (unit * quantity) + 1))));
            }
            RestClient.Builder builder = RestClient.builder().baseUrl(BASE);
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            AtomicReference<String> sent = new AtomicReference<>();
            server.expect(requestTo(TOKEN_URL)).andRespond(withSuccess(tokenJson("t", 600), MediaType.APPLICATION_JSON));
            server.expect(requestTo(BASE + "/v2/checkout/orders")).andExpect(request ->
                            sent.set(((MockClientHttpRequest) request).getBodyAsString()))
                    .andRespond(withSuccess(order("CREATED", ""), MediaType.APPLICATION_JSON));

            new PayPalPaymentGateway(builder.build(), properties("c", "s"), json, clock()).createPayment(
                    gatewayOrder(items, random.nextInt((int) goods + 1), random.nextInt(9_000), random.nextInt(500),
                            1 + random.nextInt(20_000)), "r");

            JsonNode unit = json.readTree(sent.get()).path("purchase_units").get(0);
            JsonNode breakdown = unit.path("amount").path("breakdown");
            BigDecimal itemTotal = BigDecimal.ZERO;
            BigDecimal taxTotal = BigDecimal.ZERO;
            for (JsonNode item : unit.path("items")) {
                BigDecimal quantity = new BigDecimal(item.path("quantity").asText());
                assertThat(quantity).isPositive();
                assertThat(item.path("name").asText()).hasSizeLessThanOrEqualTo(127);
                itemTotal = itemTotal.add(value(item.path("unit_amount")).multiply(quantity));
                taxTotal = taxTotal.add(value(item.path("tax")).multiply(quantity));
            }
            assertThat(itemTotal).isEqualByComparingTo(value(breakdown.path("item_total")));
            assertThat(taxTotal).isEqualByComparingTo(value(breakdown.path("tax_total")));
            assertThat(itemTotal.add(taxTotal).add(value(breakdown.path("shipping"))).add(value(breakdown.path("handling")))
                    .subtract(value(breakdown.path("discount")))).isEqualByComparingTo(value(unit.path("amount")));
        }
    }

    // ---------------------------------------------------------------- errors and retries

    @Test
    void serverAndNetworkErrorsAreRetriedWithTheSameRequestId() {
        expectToken("token", 600);
        paypal.expect(requestTo(ORDER_URL + "/capture")).andExpect(header("PayPal-Request-Id", "cap-1"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        paypal.expect(requestTo(ORDER_URL + "/capture")).andExpect(header("PayPal-Request-Id", "cap-1"))
                .andRespond(withException(new IOException("reset")));
        paypal.expect(requestTo(ORDER_URL + "/capture")).andExpect(header("PayPal-Request-Id", "cap-1"))
                .andExpect(header("Prefer", "return=representation"))
                .andRespond(withSuccess(order("COMPLETED", capture("COMPLETED", "\"custom_id\":\"order-1\",")),
                        MediaType.APPLICATION_JSON));

        GatewayPayment payment = gateway.capturePayment("PP-1", "cap-1");

        assertThat(payment.capture()).isEqualTo(new GatewayCapture("CAP-1", GatewayCapture.State.COMPLETED, usd(7315),
                "order-1", null));
        assertThat(payment.payerEmail()).isEqualTo("buyer@example.com");
        assertThat(payment.toString()).doesNotContain("buyer@example.com");
        paypal.verify();
    }

    @Test
    void givesUpAfterThreeServerErrors() {
        expectToken("token", 600);
        paypal.expect(ExpectedCount.times(3), requestTo(ORDER_URL)).andRespond(withServerError());
        assertKind(() -> gateway.getPaymentStatus("PP-1"), PaymentGatewayException.Kind.UNAVAILABLE);
        paypal.verify();
    }

    @Test
    void clientErrorsAreNeverRetriedAndAreClassified() {
        expectToken("token", 600);
        Map<String, PaymentGatewayException.Kind> issues = new LinkedHashMap<>();
        issues.put("ORDER_NOT_APPROVED", PaymentGatewayException.Kind.NOT_APPROVED);
        issues.put("INSTRUMENT_DECLINED", PaymentGatewayException.Kind.DECLINED);
        issues.put("DUPLICATE_INVOICE_ID", PaymentGatewayException.Kind.REJECTED);
        // These say nothing about whether an earlier try went through.
        List<HttpStatus> unclear = List.of(HttpStatus.CONFLICT, HttpStatus.TOO_MANY_REQUESTS);
        issues.keySet().forEach(issue -> expectCaptureError(HttpStatus.UNPROCESSABLE_ENTITY, issue));
        unclear.forEach(status -> expectCaptureError(status, "PREVIOUS_REQUEST_IN_PROGRESS"));
        expectCaptureError(HttpStatus.NOT_FOUND, "INVALID_RESOURCE_ID");

        issues.values().forEach(kind -> assertKind(() -> gateway.capturePayment("PP-1", "r"), kind));
        unclear.forEach(status -> assertKind(() -> gateway.capturePayment("PP-1", "r"),
                PaymentGatewayException.Kind.UNAVAILABLE));
        assertKind(() -> gateway.capturePayment("PP-1", "r"), PaymentGatewayException.Kind.NOT_FOUND);
        paypal.verify();
    }

    @Test
    void anAlreadyCapturedOrderReturnsItsCapture() {
        expectToken("token", 600);
        expectCaptureError(HttpStatus.UNPROCESSABLE_ENTITY, "ORDER_ALREADY_CAPTURED");
        paypal.expect(requestTo(ORDER_URL)).andRespond(withSuccess(
                order("COMPLETED", capture("COMPLETED", "\"custom_id\":\"order-1\",")), MediaType.APPLICATION_JSON));
        assertThat(gateway.capturePayment("PP-1", "r").capture().id()).isEqualTo("CAP-1");
        paypal.verify();
    }

    @Test
    void aCaptureWithoutOurReferenceIsReadAgain() {
        expectToken("token", 600);
        paypal.expect(requestTo(ORDER_URL + "/capture")).andRespond(withSuccess(
                order("COMPLETED", capture("PENDING", "")), MediaType.APPLICATION_JSON));
        paypal.expect(requestTo(ORDER_URL)).andRespond(withSuccess(order("COMPLETED",
                capture("PENDING", "\"status_details\":{\"reason\":\"PENDING_REVIEW\"},\"custom_id\":\"order-1\",")),
                MediaType.APPLICATION_JSON));
        assertThat(gateway.capturePayment("PP-1", "r").capture()).isEqualTo(new GatewayCapture("CAP-1",
                GatewayCapture.State.PENDING, usd(7315), "order-1", "PENDING_REVIEW"));
        paypal.verify();
    }

    @Test
    void anUnreadableSuccessIsAnUnknownResult() {
        expectToken("token", 600);
        paypal.expect(requestTo(ORDER_URL + "/capture")).andRespond(withSuccess("<html>", MediaType.TEXT_HTML));
        assertKind(() -> gateway.capturePayment("PP-1", "r"), PaymentGatewayException.Kind.UNAVAILABLE);
    }

    // ---------------------------------------------------------------- refund and webhooks

    @Test
    void refundCarriesOurReferenceAndAOneLineNote() {
        expectToken("token", 600);
        paypal.expect(requestTo(BASE + "/v2/payments/captures/CAP-1/refund"))
                .andExpect(header("PayPal-Request-Id", "refund-1"))
                .andExpect(content().json("""
                        {"amount":{"currency_code":"USD","value":"10.50"},"custom_id":"refund-1","note_to_payer":"Damaged pack"}""",
                        JsonCompareMode.STRICT))
                .andRespond(withSuccess("""
                        {"id":"REF-1","status":"COMPLETED","amount":{"currency_code":"USD","value":"10.50"},"custom_id":"refund-1"}""",
                        MediaType.APPLICATION_JSON));
        assertThat(gateway.refund("CAP-1", usd(1050), "Damaged\n pack", "refund-1", "refund-1"))
                .isEqualTo(new GatewayRefund("REF-1", RefundStatus.COMPLETED, usd(1050), "refund-1", null));
        paypal.verify();
    }

    @Test
    void webhookIsSentBackToPayPalExactlyAsReceived() {
        String raw = "{ \"id\":\"WH-1\",  \"event_type\":\"CHECKOUT.ORDER.APPROVED\",\n \"amount\":1.50, "
                + "\"resource\":{\"id\":\"PP-1\",\"name\":\"\\u0920\\u0947 ठेकुआ\"} }";
        expectToken("token", 600);
        paypal.expect(requestTo(VERIFY_URL))
                .andExpect(request -> assertThat(((MockClientHttpRequest) request).getBodyAsString(StandardCharsets.UTF_8))
                        .endsWith(",\"webhook_event\":" + raw + "}"))
                .andExpect(jsonPath("$.webhook_id").value("WEBHOOK-ID"))
                .andExpect(jsonPath("$.transmission_id").value("t-1"))
                .andExpect(jsonPath("$.transmission_time").value("2026-11-30T10:00:00Z"))
                .andExpect(jsonPath("$.transmission_sig").value("sig=="))
                .andExpect(jsonPath("$.cert_url").value("https://api.paypal.com/cert"))
                .andExpect(jsonPath("$.auth_algo").value("SHA256withRSA"))
                .andRespond(withSuccess("{\"verification_status\":\"SUCCESS\"}", MediaType.APPLICATION_JSON));

        GatewayEvent event = gateway.verifyAndParseWebhook(SIGNATURE, raw.getBytes(StandardCharsets.UTF_8));

        assertThat(event.id()).isEqualTo("WH-1");
        assertThat(event.type()).isEqualTo(GatewayEvent.Type.ORDER_APPROVED);
        assertThat(event.gatewayOrderId()).isEqualTo("PP-1");
        paypal.verify();
    }

    @Test
    void webhookThatPayPalDoesNotConfirmIsRefused() {
        expectToken("token", 600);
        paypal.expect(requestTo(VERIFY_URL))
                .andRespond(withSuccess("{\"verification_status\":\"FAILURE\"}", MediaType.APPLICATION_JSON));
        assertKind(() -> gateway.verifyAndParseWebhook(SIGNATURE, event("X", "{\"id\":\"1\"}")),
                PaymentGatewayException.Kind.INVALID_WEBHOOK);
        paypal.verify();
    }

    @Test
    void malformedWebhooksAreRefusedWithoutCallingPayPal() {
        for (String header : SIGNATURE.keySet()) {
            Map<String, String> incomplete = new HashMap<>(SIGNATURE);
            incomplete.remove(header);
            assertKind(() -> gateway.verifyAndParseWebhook(incomplete, event("X", "{}")),
                    PaymentGatewayException.Kind.INVALID_WEBHOOK);
        }
        for (String body : List.of("", "[]", "null", "not json", "{\"id\":\"1\"}",
                "{\"id\":\"1\",\"event_type\":\"X\",\"resource\":{}},\"webhook_id\":\"other\"",
                "{\"id\":\"1\",\"id\":\"2\",\"event_type\":\"X\",\"resource\":{}}")) {
            assertKind(() -> gateway.verifyAndParseWebhook(SIGNATURE, body.getBytes(StandardCharsets.UTF_8)),
                    PaymentGatewayException.Kind.INVALID_WEBHOOK);
        }
        assertKind(() -> gateway.verifyAndParseWebhook(SIGNATURE, new byte[]{'{', (byte) 0xff, '}'}),
                PaymentGatewayException.Kind.INVALID_WEBHOOK);
        paypal.verify();
    }

    @Test
    void captureRefundAndReversalEventsAreLinkedToTheirPayment() {
        GatewayEvent completed = parse("PAYMENT.CAPTURE.COMPLETED",
                "{\"id\":\"CAP-1\",\"supplementary_data\":{\"related_ids\":{\"order_id\":\"PP-1\"}}}");
        assertThat(completed.type()).isEqualTo(GatewayEvent.Type.CAPTURE_CHANGED);
        assertThat(completed.gatewayOrderId()).isEqualTo("PP-1");
        assertThat(completed.captureId()).isEqualTo("CAP-1");

        String refund = "{\"id\":\"REF1\",\"status\":\"COMPLETED\",\"custom_id\":\"refund-1\","
                + "\"amount\":{\"currency_code\":\"USD\",\"value\":\"5.00\"},\"links\":["
                + "{\"rel\":\"self\",\"href\":\"https://api.paypal.com/v2/payments/refunds/REF1\"},"
                + "{\"rel\":\"up\",\"href\":\"https://api.paypal.com/v2/payments/captures/CAP9\"}]}";
        GatewayEvent refunded = parse("PAYMENT.CAPTURE.REFUNDED", refund);
        assertThat(refunded.captureId()).isEqualTo("CAP9");
        assertThat(refunded.refund()).isEqualTo(
                new GatewayRefund("REF1", RefundStatus.COMPLETED, usd(500), "refund-1", null));

        assertThat(parse("PAYMENT.CAPTURE.REVERSED", refund).captureId()).isEqualTo("CAP9");
        assertThat(parse("PAYMENT.CAPTURE.REVERSED", "{\"id\":\"CAP7\",\"links\":[{\"rel\":\"up\","
                + "\"href\":\"https://api.paypal.com/v2/checkout/orders/PP-1\"}]}").captureId()).isEqualTo("CAP7");
        assertThat(parse("CUSTOMER.DISPUTE.CREATED", "{}").type()).isEqualTo(GatewayEvent.Type.OTHER);
    }

    // ---------------------------------------------------------------- helpers

    private GatewayEvent parse(String type, String resource) {
        return gateway.parseVerifiedWebhook(new String(event(type, resource), StandardCharsets.UTF_8));
    }

    private static byte[] event(String type, String resource) {
        return ("{\"id\":\"WH-1\",\"event_type\":\"" + type + "\",\"resource\":" + resource + "}")
                .getBytes(StandardCharsets.UTF_8);
    }

    private void expectToken(String value, int expiresIn) {
        paypal.expect(requestTo(TOKEN_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Basic Y2xpZW50OnNlY3JldA=="))
                .andExpect(content().string("grant_type=client_credentials"))
                .andRespond(withSuccess(tokenJson(value, expiresIn), MediaType.APPLICATION_JSON));
    }

    private void expectGet(String token) {
        paypal.expect(requestTo(ORDER_URL)).andExpect(header("Authorization", "Bearer " + token))
                .andRespond(withSuccess(order("CREATED", ""), MediaType.APPLICATION_JSON));
    }

    private void expectCaptureError(HttpStatus status, String issue) {
        paypal.expect(requestTo(ORDER_URL + "/capture")).andRespond(withStatus(status).contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"ERROR\",\"debug_id\":\"d1\",\"details\":[{\"issue\":\"" + issue + "\"}]}"));
    }

    private static void assertKind(ThrowableAssert.ThrowingCallable call, PaymentGatewayException.Kind kind) {
        assertThatThrownBy(call).isInstanceOfSatisfying(PaymentGatewayException.class,
                ex -> assertThat(ex.getKind()).isEqualTo(kind));
    }

    private static String tokenJson(String value, int expiresIn) {
        return "{\"access_token\":\"" + value + "\",\"token_type\":\"Bearer\",\"expires_in\":" + expiresIn + "}";
    }

    private static String order(String status, String payments) {
        return "{\"id\":\"PP-1\",\"status\":\"" + status + "\",\"unknown\":1,\"payer\":{\"payer_id\":\"P1\","
                + "\"email_address\":\"buyer@example.com\"},\"purchase_units\":[{\"reference_id\":\"order-1\"" + payments + "}]}";
    }

    private static String capture(String status, String extra) {
        return ",\"payments\":{\"captures\":[{\"id\":\"CAP-1\"," + extra + "\"status\":\"" + status
                + "\",\"amount\":{\"currency_code\":\"USD\",\"value\":\"73.15\"}}]}";
    }

    private static void answer(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static GatewayOrder gatewayOrder(List<GatewayOrder.Item> items, long discount, long shipping, long handling,
                                             long tax) {
        Money itemTotal = items.stream().map(item -> item.unitPrice().times(item.quantity())).reduce(usd(0), Money::plus);
        return new GatewayOrder("order-1", "ORD-2026-000001", items, itemTotal, usd(discount), usd(shipping), usd(handling),
                usd(tax), itemTotal.minus(usd(discount)).plus(usd(shipping + handling + tax)),
                new GatewayOrder.Address("Asha Kumari", "12 Main Street", null, "Edison", "NJ", "08817", "US"),
                "https://shop/return", "https://shop/cancel");
    }

    private static BigDecimal value(JsonNode amount) {
        return new BigDecimal(amount.path("value").asText());
    }

    private static Money usd(long cents) {
        return Money.ofMinor(cents, "USD");
    }

    private Clock clock() {
        Clock clock = Mockito.mock(Clock.class);
        Mockito.when(clock.instant()).thenAnswer(call -> now.get());
        return clock;
    }

    static PaymentProperties.PayPal properties(String clientId, String secret) {
        return new PaymentProperties.PayPal(PaymentProperties.Mode.SANDBOX, clientId, secret, "WEBHOOK-ID", "Bihari Bazaar",
                new PaymentProperties.ReturnUrls("https://shop/return", "https://shop/cancel"),
                new PaymentProperties.ReturnUrls("app://return", "app://cancel"), Duration.ofSeconds(1), Duration.ofSeconds(1),
                3, Duration.ofMillis(1));
    }
}
