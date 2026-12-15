package com.biharibazaar.api.order;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.outbox.OutboxDispatcher;
import com.biharibazaar.api.media.storage.MediaStorageService;
import com.biharibazaar.api.payment.domain.RefundStatus;
import com.biharibazaar.api.payment.gateway.GatewayCapture;
import com.biharibazaar.api.payment.gateway.GatewayPayment;
import com.biharibazaar.api.payment.gateway.GatewayRefund;
import com.biharibazaar.api.payment.gateway.PaymentGatewayException;
import com.biharibazaar.api.payment.service.PaymentReconciler;
import com.biharibazaar.api.payment.service.PaymentTransitions;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.InventoryFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * From a paid order to delivery through the API, with cancellations, corrections, documents and issue
 * reports.
 */
class OrderLifecycleIT extends AbstractIntegrationTest {

    private static final Money TOTAL = Money.ofMinor(7315, "USD");
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4, 5};

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private OutboxDispatcher outbox;
    @Autowired
    private PaymentReconciler reconciler;
    @Autowired
    private PaymentTransitions transitions;
    @Autowired
    private MediaStorageService storage;

    private String admin;
    private CheckoutFixtures shop;
    private InventoryFixtures staff;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
        staff = new InventoryFixtures(api, admin);
        jdbc.update("UPDATE refunds SET status = 'FAILED' WHERE status = 'PENDING'");
        jdbc.update("UPDATE payments SET status = 'CANCELLED' WHERE status IN ('CREATED', 'APPROVED', 'PENDING')");
        jdbc.update("UPDATE outbox_events SET next_attempt_at = NULL");
        when(paymentGateway.createPayment(any(), anyString())).thenAnswer(call -> new GatewayPayment(id("PP"),
                GatewayPayment.State.CREATED, "https://paypal.test/approve", null, null, null));
        paypalRefunds(RefundStatus.COMPLETED);
        saveCompany("0512345678");
    }

    // ---------------------------------------------------------------- fulfilment

    @Test
    void aPaidOrderIsPickedPackedShippedTrackedAndDeliveredWithFullHistory() {
        String warehouse = staff.staffToken("WAREHOUSE_STAFF");
        CheckoutFixtures.Item item = shop.item("12.99", 10);
        // A second batch that expires sooner, so FEFO takes one unit from each.
        jdbc.update("""
                INSERT INTO stock_batches (public_id, warehouse_id, variant_id, batch_no, expiry_date, qty_received,
                                           qty_available, qty_reserved, qty_damaged, unit_cost_minor, qc_status, status,
                                           created_at, updated_at, created_by, updated_by, version)
                SELECT UUID(), warehouse_id, variant_id, CONCAT('SOON-', UUID_SHORT()),
                       DATE_ADD(CURRENT_DATE, INTERVAL 100 DAY), 1, 1, 0, 0, unit_cost_minor, 'PASSED', 'ACTIVE',
                       UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 'test', 'test', 0
                FROM stock_batches WHERE variant_id = (SELECT id FROM product_variants WHERE sku = ?)""", item.sku());
        String barcode = id("BC");
        jdbc.update("UPDATE product_variants SET barcode = ? WHERE sku = ?", barcode, item.sku());
        Order order = pay(order(item));
        int onHand = stock(order, "qty_available");

        assertThat(work(order, "scan", Map.of("code", order.sku), warehouse).errorCode()).isEqualTo("NO_OPEN_SHIPMENT");
        assertThat(work(order, "start-picking", null, order.token).status()).isEqualTo(403);
        ApiClient.Response started = ok(work(order, "start-picking", null, warehouse));
        ok(work(order, "start-picking", null, warehouse));
        JsonNode picks = started.json().path("shipment").path("picks");
        assertThat(picks).hasSize(2);
        assertThat(picks.get(0).path("batchNo").asText()).startsWith("SOON-");
        assertThat(status(order)).isEqualTo("PROCESSING");

        assertThat(work(order, "scan", Map.of("code", "WRONG"), warehouse).errorCode()).isEqualTo("PICK_MISMATCH");
        assertThat(work(order, "scan", Map.of("code", order.sku), warehouse).errorCode()).as("batch is needed")
                .isEqualTo("PICK_MISMATCH");
        String first = picks.get(0).path("batchNo").asText();
        ok(work(order, "scan", Map.of("code", barcode, "batchNo", first), warehouse));
        assertThat(work(order, "scan", Map.of("code", barcode, "batchNo", first), warehouse).errorCode()).as("too many")
                .isEqualTo("PICK_MISMATCH");
        assertThat(work(order, "pack", box(1500), warehouse).errorCode()).isEqualTo("PICK_INCOMPLETE");
        ok(work(order, "scan", Map.of("code", order.sku, "batchNo", picks.get(1).path("batchNo").asText()), warehouse));

        assertThat(work(order, "book", booking("AWB1"), warehouse).errorCode()).isEqualTo("SHIPMENT_STATE_CONFLICT");
        assertThat(work(order, "pack", box(999), warehouse).status()).as("lighter than its 1000 g contents").isEqualTo(400);
        ok(work(order, "pack", box(1500), warehouse));
        assertThat(status(order)).isEqualTo("PACKED");
        assertThat(work(order, "ship", null, warehouse).errorCode()).isEqualTo("PRIOR_NOTICE_REQUIRED");
        ok(api.put(path(order, "prior-notice"), Map.of("confirmationNumber", "PN12345678"), warehouse));
        assertThat(work(order, "ship", null, warehouse).errorCode()).isEqualTo("SHIPMENT_STATE_CONFLICT");

        assertThat(work(order, "book", Map.of("provider", "MANUAL"), warehouse).json().path("fieldErrors")).hasSize(2);
        assertThat(work(order, "book", Map.of("provider", "DHL", "carrier", "x", "trackingNumber", "1234"), warehouse)
                .status()).isEqualTo(400);
        assertThat(work(order, "book", Map.of("provider", "MANUAL", "carrier", "DHL", "trackingNumber", "1234",
                "trackingUrl", "javascript:alert(1)"), warehouse).status()).isEqualTo(400);
        String awb = id("AWB");
        ok(work(order, "book", booking(id("OLD")), warehouse));
        ok(work(order, "cancel-booking", null, warehouse));
        ok(work(order, "book", booking(id("OLD")), warehouse));
        assertThat(work(order, "ship", null, warehouse).errorCode()).isEqualTo("DOCUMENTS_REQUIRED");
        ok(work(order, "documents", null, warehouse));
        ok(work(order, "book", booking(awb), warehouse));
        assertThat(work(order, "ship", null, warehouse).errorCode()).as("the documents show the old air waybill")
                .isEqualTo("DOCUMENTS_REQUIRED");
        JsonNode documents = ok(work(order, "documents", null, warehouse)).json();
        assertThat(documents).hasSize(4);

        String invoice = pdf("/api/v1/warehouse/documents/" + find(documents, "COMMERCIAL_INVOICE"), warehouse);
        assertThat(invoice).contains("Commercial Invoice", "Maa Annapurna Foods", "0512345678", "10AABCU9603R1ZX",
                "10423010000123", "12345678901", "Asha Kumari", "Edison, NJ 08817, US", "1905", "India", "DDP", awb,
                "PN12345678", "1.000 kg", "1.500 kg", "12.99", "25.98", "35.50", "61.48");
        String list = pdf("/api/v1/warehouse/documents/" + find(documents, "PACKING_LIST"), warehouse);
        assertThat(list).contains("Packing List", order.sku, "1.500 kg", "30.0 x 20.0 x 15.0").doesNotContain("25.98");

        ok(work(order, "ship", null, warehouse));
        assertThat(work(order, "ship", null, warehouse).errorCode()).isEqualTo("NO_OPEN_SHIPMENT");
        assertThat(status(order)).isEqualTo("SHIPPED");
        assertThat(stock(order, "qty_available")).isEqualTo(onHand - 2);
        assertThat(stock(order, "qty_reserved")).isZero();
        assertThat(cancel(order).errorCode()).isEqualTo("ORDER_NOT_CANCELLABLE");

        String shipment = shipment(order);
        for (String next : List.of("IN_TRANSIT", "CUSTOMS_CLEARANCE", "OUT_FOR_DELIVERY", "DELIVERED")) {
            ok(track(shipment, next, null, warehouse));
            assertThat(status(order)).isEqualTo(next);
        }
        outbox.dispatchDue();
        verify(notificationService).sendOrderShipped(any(), argThat(ref -> ref.orderNumber().equals(order.number)),
                argThat(parcel -> parcel.carrier().equals("DHL Express") && parcel.trackingNumber().equals(awb)
                        && parcel.trackingUrl().equals("https://track.example.com/" + awb)));
        verify(notificationService).sendOrderDelivered(any(), argThat(ref -> ref.orderNumber().equals(order.number)),
                anyString(), argThat(products -> products.size() == 1));

        JsonNode mine = ok(api.get("/api/v1/orders/" + order.id, order.token)).json();
        assertThat(mine.path("timeline")).extracting(e -> e.path("status").asText()).containsExactly("PENDING_PAYMENT",
                "PAID", "PROCESSING", "PACKED", "SHIPPED", "IN_TRANSIT", "CUSTOMS_CLEARANCE", "OUT_FOR_DELIVERY", "DELIVERED");
        assertThat(mine.path("shipments").get(0).path("trackingUrl").asText()).isEqualTo("https://track.example.com/" + awb);
        assertThat(mine.path("shipments").get(0).path("events")).hasSize(5);
        assertThat(mine.path("cancellable").asBoolean()).isFalse();
        assertThat(mine.path("reportIssuesUntil").asText()).isNotBlank();
        assertThat(mine.path("order").path("paymentStatus").asText()).isEqualTo("PAID");
        assertThat(api.get("/api/v1/orders", order.token).json().path("content").get(0).path("itemCount").asInt()).isEqualTo(2);
        JsonNode history = adminView(order).path("history");
        assertThat(history).extracting(e -> e.path("actor").asText()).containsExactly("CUSTOMER", "PAYMENT", "STAFF",
                "STAFF", "STAFF", "STAFF", "STAFF", "STAFF", "STAFF");
        assertThat(history.get(2).path("actorId").asText()).isNotBlank();

        String stranger = shop.customer();
        assertThat(api.get("/api/v1/orders/" + order.id, stranger).status()).isEqualTo(404);
        assertThat(download("/api/v1/orders/" + order.id + "/invoice", stranger).getStatusCode().value()).isEqualTo(404);
        assertThat(api.get("/api/v1/warehouse/documents/" + find(documents, "PACKING_LIST"), order.token).status())
                .isEqualTo(403);
    }

    @Test
    void trackingIgnoresRepeatsKeepsLateUpdatesInTheTimelineAndRefusesImpossibleOnes() {
        Order order = shipped();
        String shipment = shipment(order);
        jdbc.update("UPDATE shipments SET shipped_at = '2026-01-01' WHERE public_id = ?", shipment);
        jdbc.update("UPDATE shipment_events SET occurred_at = '2026-01-01' WHERE shipment_id = "
                + "(SELECT id FROM shipments WHERE public_id = ?)", shipment);
        for (int i = 0; i < 2; i++) {
            ok(track(shipment, "OUT_FOR_DELIVERY", "2026-01-05T00:00:00Z", admin));
        }
        ok(track(shipment, "IN_TRANSIT", "2026-01-03T00:00:00Z", admin));
        assertThat(status(order)).isEqualTo("OUT_FOR_DELIVERY");
        assertThat(api.get("/api/v1/orders/" + order.id, order.token).json().path("shipments").get(0).path("events"))
                .extracting(e -> e.path("status").asText()).containsExactly("SHIPPED", "IN_TRANSIT", "OUT_FOR_DELIVERY");

        assertThat(track(shipment, "IN_TRANSIT", "2026-01-06T00:00:00Z", admin).errorCode())
                .isEqualTo("SHIPMENT_STATE_CONFLICT");
        assertThat(track(shipment, "SHIPPED", null, admin).status()).isEqualTo(400);
        assertThat(track(shipment, "PACKED", null, admin).status()).isEqualTo(400);
        assertThat(track(shipment, "DELIVERED", "2025-12-31T00:00:00Z", admin).status()).isEqualTo(400);
        assertThat(track(shipment, "DELIVERED", Instant.now().plusSeconds(3600).toString(), admin).status()).isEqualTo(400);
        assertThat(track("unknown", "DELIVERED", null, admin).status()).isEqualTo(404);
        assertThat(track(shipment, "DELIVERED", null, order.token).status()).isEqualTo(403);

        // Marked as delivered by mistake: the correction also moves the parcel, and tracking continues.
        ok(track(shipment, "DELIVERED", null, admin));
        ok(override(order, "IN_TRANSIT", admin));
        assertThat(adminView(order).path("shipments").get(0).path("status").asText()).isEqualTo("IN_TRANSIT");
        ok(track(shipment, "DELIVERED", null, admin));
        assertThat(status(order)).isEqualTo("DELIVERED");

        // A refunded order keeps its status.
        Order refunded = shipped();
        ok(refund(refunded));
        assertThat(status(refunded)).isEqualTo("REFUNDED");
        ok(track(shipment(refunded), "DELIVERED", null, admin));
        assertThat(status(refunded)).isEqualTo("REFUNDED");
        assertThat(adminView(refunded).path("shipments").get(0).path("status").asText()).isEqualTo("DELIVERED");
    }

    @Test
    void anUnusableBatchIsReplacedWhenPickingStarts() {
        CheckoutFixtures.Item item = shop.item("12.99", 10);
        Order order = pay(order(item));
        jdbc.update("UPDATE stock_batches SET expiry_date = DATE_ADD(CURRENT_DATE, INTERVAL 5 DAY) WHERE variant_id = "
                + "(SELECT id FROM product_variants WHERE sku = ?)", item.sku());
        assertThat(work(order, "start-picking", null, admin).errorCode()).isEqualTo("INSUFFICIENT_STOCK");
        assertThat(status(order)).isEqualTo("PAID");
        assertThat(stock(order, "qty_reserved")).as("the failed attempt changed nothing").isEqualTo(2);

        String batch = staff.stockBatches(item.variantId(), new int[][]{{5, 200}}).getFirst();
        JsonNode picks = ok(work(order, "start-picking", null, admin)).json().path("shipment").path("picks");
        assertThat(picks).hasSize(1);
        assertThat(picks.get(0).path("batchNo").asText()).isEqualTo(jdbc.queryForObject(
                "SELECT batch_no FROM stock_batches WHERE public_id = ?", String.class, batch));
        assertThat(stock(order, "qty_reserved")).isEqualTo(2);

        Order lost = paid();
        jdbc.update("UPDATE inventory_reservations SET status = 'RELEASED' WHERE order_reference = ?", lost.number);
        assertThat(work(lost, "start-picking", null, admin).errorCode()).isEqualTo("STOCK_NOT_ALLOCATED");
    }

    // ---------------------------------------------------------------- cancellation

    @Test
    void cancellingAPaidOrderRefundsItAndReturnsTheStockOnce() throws Exception {
        Order order = paid();
        ok(work(order, "start-picking", null, admin));
        assertThat(api.post("/api/v1/orders/" + order.id + "/cancel", Map.of("reason", "x"), shop.customer()).status())
                .isEqualTo(404);
        assertThat(api.get("/api/v1/orders/" + order.id, order.token).json().path("cancellable").asBoolean()).isTrue();
        List<ApiClient.Response> responses = together(4, () -> cancel(order));
        assertThat(responses).allSatisfy(response -> ok(response));
        verify(paymentGateway, times(1)).refund(any(), eq(TOTAL), eq("Order cancelled"), any(), any());
        JsonNode view = adminView(order);
        assertThat(view.path("order").path("status").asText()).isEqualTo("CANCELLED");
        assertThat(view.path("order").path("paymentStatus").asText()).isEqualTo("REFUNDED");
        assertThat(view.path("cancelReason").asText()).isEqualTo("Ordered by mistake");
        assertThat(view.path("history")).hasSize(4);
        assertThat(view.path("shipments").get(0).path("status").asText()).isEqualTo("CANCELLED");
        assertThat(stock(order, "qty_reserved")).isZero();
        assertThat(work(order, "scan", Map.of("code", order.sku), admin).errorCode()).isEqualTo("SHIPMENT_STATE_CONFLICT");
        outbox.dispatchDue();
        verify(notificationService).sendOrderCancelled(any(), argThat(ref -> ref.orderNumber().equals(order.number)), eq(true));
        verify(notificationService).sendRefundIssued(any(), argThat(ref -> ref.orderNumber().equals(order.number)),
                anyString(), eq("73.15 USD"));
    }

    @Test
    void customersCannotCancelPackedOrdersButAdminsCan() {
        Order order = packed();
        assertThat(cancel(order).errorCode()).isEqualTo("ORDER_NOT_CANCELLABLE");
        assertThat(adminAction(order, "cancel", staff.staffToken("SUPPORT")).status()).isEqualTo(403);
        ok(adminAction(order, "hold", admin));
        assertThat(cancel(order).errorCode()).isEqualTo("ORDER_NOT_CANCELLABLE");
        ok(adminAction(order, "cancel", admin));
        assertThat(status(order)).isEqualTo("CANCELLED");
        assertThat(stock(order, "qty_reserved")).isZero();
        verify(paymentGateway).refund(any(), eq(TOTAL), any(), any(), any());
    }

    @Test
    void onlyTheRestIsRefundedAfterAPartialRefund() {
        Order order = paid();
        ok(refund(order, "10.00"));
        assertThat(status(order)).isEqualTo("PAID");
        ok(cancel(order));
        verify(paymentGateway).refund(any(), eq(Money.ofMinor(6315, "USD")), any(), any(), any());
        assertThat(paymentStatus(order)).isEqualTo("REFUNDED");
    }

    @Test
    void anUnansweredRefundIsRetriedAndARefusedOneIsFlagged() {
        Order unanswered = paid();
        doThrow(new PaymentGatewayException(PaymentGatewayException.Kind.UNAVAILABLE, "X", "test"))
                .when(paymentGateway).refund(any(), any(), any(), any(), any());
        ok(cancel(unanswered));
        assertThat(status(unanswered)).isEqualTo("CANCELLED");
        assertThat(paymentStatus(unanswered)).isEqualTo("PAID");
        paypalRefunds(RefundStatus.COMPLETED);
        reconciler.reconcile(Instant.now().plusSeconds(600));
        assertThat(paymentStatus(unanswered)).isEqualTo("REFUNDED");
        assertThat(status(unanswered)).isEqualTo("CANCELLED");

        Order refused = paid();
        doThrow(new PaymentGatewayException(PaymentGatewayException.Kind.REJECTED, "REFUND_FAILED", "test"))
                .when(paymentGateway).refund(any(), any(), any(), any(), any());
        ok(cancel(refused));
        assertThat(adminView(refused).path("reviewReason").asText()).isEqualTo("REFUND_FAILED");
        outbox.dispatchDue();
        verify(notificationService, atLeastOnce()).sendOrderReviewAlert(any(),
                argThat(ref -> ref.orderNumber().equals(refused.number)), anyString(), anyString());
        paypalRefunds(RefundStatus.COMPLETED);
        ok(refund(refused));
        assertThat(paymentStatus(refused)).isEqualTo("REFUNDED");
    }

    @Test
    void anUnpaidOrderIsCancelledWithoutARefundAndLateMoneyPutsItOnHold() {
        Order order = order(shop.item("12.99", 10));
        String paypalId = start(order);
        ok(cancel(order));
        assertThat(status(order)).isEqualTo("CANCELLED");
        assertThat(stock(order, "qty_reserved")).isZero();
        verify(paymentGateway, never()).refund(any(), any(), any(), any(), any());
        assertThat(capture(order, paypalId).json().path("orderStatus").asText()).isEqualTo("CANCELLED");
        verify(paymentGateway, never()).capturePayment(eq(paypalId), anyString());
        assertThat(download("/api/v1/orders/" + order.id + "/invoice", order.token).getStatusCode().value()).isEqualTo(422);

        Long paymentId = jdbc.queryForObject("SELECT id FROM payments WHERE paypal_order_id = ?", Long.class, paypalId);
        transitions.apply(paymentId, captured(order, paypalId));
        assertThat(status(order)).isEqualTo("ON_HOLD");
        assertThat(adminView(order).path("reviewReason").asText()).isEqualTo("PAID_AFTER_EXPIRY");
        assertThat(adminAction(order, "resume", admin).errorCode()).isEqualTo("INVALID_ORDER_TRANSITION");
        ok(adminAction(order, "cancel", admin));
        assertThat(status(order)).isEqualTo("CANCELLED");
        assertThat(paymentStatus(order)).isEqualTo("REFUNDED");
    }

    @Test
    void anOrderCannotBeCancelledWhileItsPaymentIsBeingConfirmed() {
        Order order = order(shop.item("12.99", 10));
        start(order);
        jdbc.update("UPDATE orders SET capture_token = UUID(), capture_started_at = UTC_TIMESTAMP(6) WHERE public_id = ?",
                order.id);
        assertThat(api.get("/api/v1/orders/" + order.id, order.token).json().path("cancellable").asBoolean()).isFalse();
        assertThat(cancel(order).errorCode()).isEqualTo("PAYMENT_IN_PROGRESS");
        assertThat(status(order)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void cancellingAndShippingAtTheSameTimeNeverDoesBoth() throws Exception {
        for (int round = 0; round < 3; round++) {
            Order order = booked();
            int onHand = stock(order, "qty_available");
            AtomicInteger turn = new AtomicInteger();
            List<ApiClient.Response> responses = together(2, () -> turn.getAndIncrement() == 0
                    ? work(order, "ship", null, admin) : adminAction(order, "cancel", admin));
            assertThat(responses.stream().filter(response -> response.status() == 200)).hasSize(1);
            boolean shipped = status(order).equals("SHIPPED");
            assertThat(stock(order, "qty_available")).isEqualTo(shipped ? onHand - 2 : onHand);
            assertThat(stock(order, "qty_reserved")).isZero();
            assertThat(paymentStatus(order)).isEqualTo(shipped ? "PAID" : "REFUNDED");
        }
    }

    // ---------------------------------------------------------------- documents

    @Test
    void theInvoiceIsCreatedOnceAndStoredEncrypted() throws Exception {
        Order order = paid();
        jdbc.update("DELETE FROM company_settings");
        assertThat(download("/api/v1/orders/" + order.id + "/invoice", order.token).getStatusCode().value()).isEqualTo(422);
        saveCompany("");
        List<String> numbers = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            for (Future<String> text : pool.invokeAll(Collections.<Callable<String>>nCopies(4,
                    () -> pdf("/api/v1/orders/" + order.id + "/invoice", order.token)))) {
                assertThat(text.get()).contains("Tax Invoice", "Maa Annapurna Foods", order.number, "12.99", "35.50",
                        "73.15 USD", "Asha Kumari");
                numbers.add(text.get().replaceAll("(?s).*(INV-\\d{4}-\\d+).*", "$1"));
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(numbers).allMatch(number -> number.equals(numbers.getFirst()));
        List<String> keys = jdbc.queryForList("SELECT d.file_key FROM order_documents d JOIN orders o ON o.id = d.order_id "
                + "WHERE o.public_id = ?", String.class, order.id);
        assertThat(keys).hasSize(1);
        byte[] stored = storage.readHead(keys.getFirst(), 1_000_000);
        assertThat(new String(stored, StandardCharsets.ISO_8859_1)).doesNotContain("%PDF", order.number);

        ok(work(order, "start-picking", null, admin));
        ok(work(order, "scan", Map.of("code", order.sku, "quantity", 2), admin));
        assertThat(work(order, "documents", null, admin).errorCode()).isEqualTo("COMPANY_SETTINGS_INCOMPLETE");
        saveCompany("0512345678");
        assertThat(work(order, "documents", null, admin).errorCode()).isEqualTo("SHIPMENT_STATE_CONFLICT");
    }

    @Test
    void companySettingsAreCheckedAndOnlyForAdmins() {
        String path = "/api/v1/admin/company-settings";
        assertThat(api.get(path, staff.staffToken("SUPPORT")).status()).isEqualTo(403);
        Map<String, Object> bad = company("bad");
        bad.put("gstin", "123");
        bad.put("fssaiLicenseNo", "1");
        assertThat(api.put(path, bad, admin).json().path("fieldErrors")).hasSize(3);
        saveCompany("");
        JsonNode saved = api.get(path, admin).json();
        assertThat(saved.path("configured").asBoolean()).isTrue();
        assertThat(saved.path("missingForExport")).extracting(JsonNode::asText).containsExactly("iec");
    }

    // ---------------------------------------------------------------- admin

    @Test
    void ordersAreHeldResumedNotedAndForcedWithTheRightRoles() {
        String support = staff.staffToken("SUPPORT");
        String plainAdmin = staff.staffToken("ADMIN");
        Order order = paid();
        assertThat(adminAction(order, "hold", support).status()).isEqualTo(403);
        ok(adminAction(order, "hold", plainAdmin));
        assertThat(adminAction(order, "hold", plainAdmin).errorCode()).isEqualTo("INVALID_ORDER_TRANSITION");
        assertThat(work(order, "start-picking", null, admin).errorCode()).isEqualTo("SHIPMENT_STATE_CONFLICT");
        assertThat(adminView(order).path("heldFrom").asText()).isEqualTo("PAID");
        ok(adminAction(order, "resume", plainAdmin));
        ok(api.post("/api/v1/admin/orders/" + order.id + "/notes", Map.of("note", "Secret note"), support));
        assertThat(adminView(order).path("notes").get(0).path("note").asText()).isEqualTo("Secret note");
        assertThat(api.get("/api/v1/orders/" + order.id, order.token).raw()).doesNotContain("Secret note", "Checking");

        assertThat(override(order, "PACKED", plainAdmin).status()).isEqualTo(403);
        assertThat(api.post("/api/v1/admin/orders/" + order.id + "/status-override", Map.of("status", "PACKED"), admin)
                .status()).as("a reason is required").isEqualTo(400);
        assertThat(override(order, "SHIPPED", admin).errorCode()).isEqualTo("INVALID_ORDER_TRANSITION");
        ok(override(order, "PROCESSING", admin));
        JsonNode last = adminView(order).path("history").get(4);
        assertThat(last.path("override").asBoolean()).isTrue();
        assertThat(last.path("note").asText()).isEqualTo("Correcting a mistake");
        // The warehouse can continue after corrections in both directions.
        ok(work(order, "start-picking", null, admin));
        ok(override(order, "PAID", admin));
        ok(work(order, "start-picking", null, admin));
        assertThat(status(order)).isEqualTo("PROCESSING");

        Order unpaid = order(shop.item("12.99", 10));
        assertThat(adminAction(unpaid, "hold", admin).errorCode()).isEqualTo("INVALID_ORDER_TRANSITION");
        assertThat(override(unpaid, "PAID", admin).errorCode()).isEqualTo("INVALID_ORDER_TRANSITION");
        assertThat(api.get("/api/v1/warehouse/orders/" + unpaid.id, admin).status()).isEqualTo(404);
    }

    @Test
    void ordersAreSearchedAndExportedSafely() {
        Order order = paid();
        String customer = adminView(order).path("customerId").asText();
        jdbc.update("UPDATE users SET full_name = '=HYPERLINK(1)' WHERE public_id = ?", customer);
        String email = adminView(order).path("customerEmail").asText();
        String query = "?status=PAID&paymentStatus=PAID&state=NJ&country=US&flagged=false&from=2026-01-01T00:00:00Z&customer="
                + email;
        JsonNode found = ok(api.get("/api/v1/admin/orders" + query, staff.staffToken("SUPPORT"))).json().path("content");
        assertThat(found).hasSize(1);
        assertThat(found.get(0).path("orderNumber").asText()).isEqualTo(order.number);
        for (String other : List.of("?state=NY&orderNumber=", "?paymentStatus=UNPAID&orderNumber=", "?status=PACKED&orderNumber=",
                "?to=2026-01-01T00:00:00Z&orderNumber=", "?flagged=true&orderNumber=", "?country=CA&orderNumber=",
                "?customer=nobody%25&orderNumber=")) {
            assertThat(api.get("/api/v1/admin/orders" + other + order.number, admin).json().path("content")).as(other).isEmpty();
        }
        assertThat(api.get("/api/v1/admin/orders?sort=userId", admin).status()).isEqualTo(400);
        assertThat(api.get("/api/v1/admin/orders", order.token).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/admin/orders/export", staff.staffToken("SUPPORT")).status()).isEqualTo(403);

        ResponseEntity<byte[]> export = download("/api/v1/admin/orders/export" + query, admin);
        assertThat(export.getStatusCode().value()).isEqualTo(200);
        assertThat(export.getHeaders().getFirst("Content-Type")).startsWith("text/csv");
        String csv = new String(export.getBody(), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("﻿order_number,").contains(order.number, ",'=HYPERLINK(1),", ",73.15,");
        assertThat(csv.lines()).hasSize(2);
    }

    @Test
    void theWarehouseListShowsOnlyOrdersToWorkOn() {
        Order order = paid();
        Order unpaid = order(shop.item("12.99", 10));
        assertThat(queue("?status=PAID&size=100")).contains(order.number).doesNotContain(unpaid.number);
        assertThat(queue("?status=PACKED&size=100")).doesNotContain(order.number);
        assertThat(api.get("/api/v1/warehouse/orders?status=DELIVERED", admin).status()).isEqualTo(400);
        assertThat(api.get("/api/v1/warehouse/orders", order.token).status()).isEqualTo(403);
    }

    // ---------------------------------------------------------------- issue reports

    @Test
    void anIssueIsReportedWithPrivatePhotosAndRefundedOnce() throws Exception {
        Order order = paid();
        assertThat(upload(order, PNG, order.token).errorCode()).isEqualTo("ISSUE_NOT_ALLOWED");
        order = delivered();
        assertThat(upload(order, "<svg/>".getBytes(StandardCharsets.UTF_8), order.token).status()).isEqualTo(400);
        assertThat(upload(order, PNG, shop.customer()).status()).isEqualTo(404);
        String photo = upload(order, PNG, order.token).json().path("photoId").asText();
        String key = jdbc.queryForObject("SELECT file_key FROM order_issue_photos WHERE public_id = ?", String.class, photo);
        assertThat(new String(storage.readHead(key, 1000), StandardCharsets.ISO_8859_1))
                .doesNotContain(new String(PNG, StandardCharsets.ISO_8859_1));

        assertThat(report(order, "DAMAGED", 1, List.of()).status()).as("photos are required").isEqualTo(400);
        assertThat(report(order, "DAMAGED", 3, List.of(photo)).status()).as("more than ordered").isEqualTo(400);
        assertThat(report(order, "DAMAGED", 1, List.of("unknown")).status()).isEqualTo(400);
        ApiClient.Response reported = report(order, "DAMAGED", 1, List.of(photo));
        assertThat(reported.status()).as(reported.raw()).isEqualTo(201);
        String issue = reported.json().path("publicId").asText();
        assertThat(report(order, "DAMAGED", 1, List.of(photo)).status()).as("the photo was used").isEqualTo(400);
        assertThat(report(order, "MISSING_ITEM", 2, null).status()).as("one unit was reported").isEqualTo(400);

        ResponseEntity<byte[]> mine = download("/api/v1/orders/" + order.id + "/issue-photos/" + photo, order.token);
        assertThat(mine.getBody()).isEqualTo(PNG);
        assertThat(mine.getHeaders().getFirst("Content-Type")).isEqualTo("image/png");
        assertThat(mine.getHeaders().getFirst("Cache-Control")).isEqualTo("no-store");
        assertThat(api.get("/api/v1/orders/" + order.id + "/issue-photos/" + photo, shop.customer()).status()).isEqualTo(404);
        String support = staff.staffToken("SUPPORT");
        assertThat(download("/api/v1/admin/issues/" + issue + "/photos/" + photo, support).getBody()).isEqualTo(PNG);
        assertThat(api.get("/api/v1/admin/issues/" + issue, staff.staffToken("WAREHOUSE_STAFF")).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/admin/issues?status=OPEN&size=100", support).raw()).contains(issue);

        Map<String, Object> refund = Map.of("amount", "12.99", "note", "Sorry, refunded");
        assertThat(api.post("/api/v1/admin/issues/" + issue + "/refund", refund, staff.staffToken("WAREHOUSE_STAFF"))
                .status()).isEqualTo(403);
        assertThat(api.post("/api/v1/admin/issues/" + issue + "/refund", Map.of("amount", "73.16", "note", "x"), support)
                .errorCode()).isEqualTo("REFUND_LIMIT_EXCEEDED");
        List<ApiClient.Response> decisions = together(3,
                () -> api.post("/api/v1/admin/issues/" + issue + "/refund", refund, admin));
        assertThat(decisions.stream().filter(r -> r.status() == 200)).hasSize(1);
        assertThat(decisions.stream().filter(r -> r.status() != 200))
                .allSatisfy(r -> assertThat(r.errorCode()).isEqualTo("ISSUE_ALREADY_DECIDED"));
        verify(paymentGateway, times(1)).refund(any(), eq(Money.ofMinor(1299, "USD")), any(), any(), any());
        assertThat(status(order)).isEqualTo("DELIVERED");
        assertThat(paymentStatus(order)).isEqualTo("PARTIALLY_REFUNDED");
        JsonNode answer = api.get("/api/v1/orders/" + order.id + "/issues", order.token).json().get(0);
        assertThat(answer.path("status").asText()).isEqualTo("REFUND_APPROVED");
        assertThat(answer.path("resolutionNote").asText()).isEqualTo("Sorry, refunded");

        jdbc.update("UPDATE orders SET delivered_at = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 8 DAY) WHERE public_id = ?", order.id);
        assertThat(report(order, "MISSING_ITEM", 1, null).errorCode()).isEqualTo("ISSUE_NOT_ALLOWED");
    }

    @Test
    void clothesThatDoNotFitAreExchangedForAnotherSizeOfTheSameProduct() {
        Order food = delivered();
        assertThat(sizeExchange(food, food.variantId).status()).as("food has no sizes").isEqualTo(400);

        CheckoutFixtures.Item item = shop.item("12.99", 10);
        assertThat(api.post("/api/v1/admin/duties/rates", Map.of("hsCode", "6204", "ratePercent", "10"), admin).status())
                .isIn(201, 409);
        jdbc.update("UPDATE products SET product_type = 'APPAREL', veg = FALSE, hs_code = '620442', fabric = 'Silk', "
                + "fabric_composition = '100% silk', care_instructions = 'Dry clean only' WHERE public_id = ?",
                item.productId());
        jdbc.update("UPDATE product_variants SET size_label = 'M', name = 'M' WHERE sku = ?", item.sku());
        Order order = pay(order(item));
        ship(order, 2);
        ok(track(shipment(order), "DELIVERED", null, admin));

        CatalogFixtures catalog = new CatalogFixtures(api, restTemplate, jdbc, admin);
        String large = variant(catalog, item, "L", "12.99");
        String dearer = variant(catalog, item, "XL", "14.99");
        catalog.stock(item.sku() + "-L", 5, 1);
        catalog.stock(item.sku() + "-XL", 5, 1);
        assertThat(sizeExchange(order, null).status()).as("the size is needed").isEqualTo(400);
        assertThat(sizeExchange(order, order.variantId).status()).as("the same size").isEqualTo(400);
        assertThat(sizeExchange(order, dearer).status()).as("costs more").isEqualTo(400);
        ApiClient.Response reported = sizeExchange(order, large);
        assertThat(reported.status()).as(reported.raw()).isEqualTo(201);
        assertThat(reported.json().path("items").get(0).path("exchange").path("sku").asText()).isEqualTo(item.sku() + "-L");
        String issue = reported.json().path("publicId").asText();

        assertThat(api.post("/api/v1/admin/issues/" + issue + "/reship", Map.of("note", "x"), admin).errorCode())
                .isEqualTo("ISSUE_NOT_ALLOWED");
        String missing = report(order, "MISSING_ITEM", 1, null).json().path("publicId").asText();
        assertThat(api.post("/api/v1/admin/issues/" + missing + "/exchange", Map.of("note", "x"), admin).errorCode())
                .isEqualTo("ISSUE_NOT_ALLOWED");
        ok(api.post("/api/v1/admin/issues/" + issue + "/exchange", Map.of("note", "Size L is on its way"), admin));
        assertThat(api.get("/api/v1/orders/" + order.id + "/issues", order.token).json().findValuesAsText("status"))
                .contains("EXCHANGE_APPROVED");

        Order exchange = new Order(order.token, order.id, order.number, item.sku() + "-L", large);
        assertThat(stock(exchange, "qty_reserved")).isEqualTo(1);
        assertThat(stock(order, "qty_reserved")).isZero();
        JsonNode documents = ship(exchange, 1);
        String invoice = pdf("/api/v1/warehouse/documents/" + find(documents, "COMMERCIAL_INVOICE"), admin);
        assertThat(invoice).contains("(L)", "100% silk", "620442", "12.99");
        assertThat(invoice.replaceAll("\\s+", "")).contains("Sizeexchangefor" + item.sku());
        assertThat(stock(exchange, "qty_reserved")).isZero();
    }

    @Test
    void aReplacementIsPickedAndShippedWithoutChangingTheOrder() {
        Order order = delivered();
        String rejected = report(order, "MISSING_ITEM", 1, null).json().path("publicId").asText();
        ok(api.post("/api/v1/admin/issues/" + rejected + "/reject", Map.of("note", "Please send details"), admin));
        String issue = report(order, "MISSING_ITEM", 1, null).json().path("publicId").asText();
        ok(api.post("/api/v1/admin/issues/" + issue + "/reship", Map.of("note", "On its way"), admin));
        assertThat(stock(order, "qty_reserved")).isEqualTo(1);
        assertThat(queue("?size=100")).contains(order.number);
        String second = report(order, "MISSING_ITEM", 1, null).json().path("publicId").asText();
        assertThat(api.post("/api/v1/admin/issues/" + second + "/reship", Map.of("note", "Another"), admin).errorCode())
                .as("one parcel at a time").isEqualTo("SHIPMENT_STATE_CONFLICT");

        int onHand = stock(order, "qty_available");
        JsonNode documents = ship(order, 1);
        String invoice = pdf("/api/v1/warehouse/documents/" + find(documents, "COMMERCIAL_INVOICE"), admin);
        assertThat(invoice).contains("CI-" + order.number + "-R1", "Free replacement", "12.99").doesNotContain("35.50");
        assertThat(stock(order, "qty_available")).isEqualTo(onHand - 1);
        JsonNode view = adminView(order);
        assertThat(view.path("order").path("status").asText()).isEqualTo("DELIVERED");
        assertThat(view.path("shipments")).extracting(s -> s.path("kind").asText()).containsExactly("ORIGINAL", "RESHIP");
        ok(track(view.path("shipments").get(1).path("shipmentId").asText(), "DELIVERED", null, admin));
        assertThat(status(order)).isEqualTo("DELIVERED");

        // A full refund stops the next replacement and frees its stock.
        ok(api.post("/api/v1/admin/issues/" + second + "/reship", Map.of("note", "Another"), admin));
        assertThat(stock(order, "qty_reserved")).isEqualTo(1);
        ok(refund(order));
        assertThat(stock(order, "qty_reserved")).isZero();
        assertThat(adminView(order).path("shipments").get(2).path("status").asText()).isEqualTo("CANCELLED");
    }

    // ---------------------------------------------------------------- helpers

    private Order order(CheckoutFixtures.Item item) {
        String token = shop.customer();
        String addressId = shop.address(token, "NJ", "08817");
        shop.add(token, item, 2);
        ApiClient.Response placed = api.exchange(HttpMethod.POST, "/api/v1/orders", Map.of("addressId", addressId,
                "serviceLevel", "STANDARD", "expectedTotal", "73.15"), token,
                Map.of("Idempotency-Key", UUID.randomUUID().toString()));
        assertThat(placed.status()).as(placed.raw()).isEqualTo(201);
        return new Order(token, placed.json().path("publicId").asText(), placed.json().path("orderNumber").asText(),
                item.sku(), item.variantId());
    }

    private Order paid() {
        return pay(order(shop.item("12.99", 10)));
    }

    private Order pay(Order order) {
        String paypalId = start(order);
        GatewayPayment result = captured(order, paypalId);
        doAnswer(call -> result).when(paymentGateway).capturePayment(eq(paypalId), anyString());
        assertThat(capture(order, paypalId).json().path("orderStatus").asText()).isEqualTo("PAID");
        return order;
    }

    private Order packed() {
        Order order = paid();
        pick(order, 2);
        return order;
    }

    private Order booked() {
        Order order = packed();
        book(order);
        return order;
    }

    private Order shipped() {
        Order order = paid();
        ship(order, 2);
        return order;
    }

    private Order delivered() {
        Order order = shipped();
        ok(track(shipment(order), "DELIVERED", null, admin));
        return order;
    }

    private void pick(Order order, int quantity) {
        ok(work(order, "start-picking", null, admin));
        ok(work(order, "scan", Map.of("code", order.sku, "quantity", quantity), admin));
        ok(work(order, "pack", box(1500), admin));
    }

    private JsonNode book(Order order) {
        ok(api.put(path(order, "prior-notice"), Map.of("confirmationNumber", "PN12345678"), admin));
        ok(work(order, "book", booking(id("AWB")), admin));
        return ok(work(order, "documents", null, admin)).json();
    }

    private JsonNode ship(Order order, int quantity) {
        pick(order, quantity);
        JsonNode documents = book(order);
        ok(work(order, "ship", null, admin));
        return documents;
    }

    private String start(Order order) {
        return ok(api.exchange(HttpMethod.POST, "/api/v1/orders/" + order.id + "/paypal/create", Map.of("platform", "WEB"),
                order.token, Map.of("Idempotency-Key", UUID.randomUUID().toString()))).json().path("paypalOrderId").asText();
    }

    private ApiClient.Response capture(Order order, String paypalId) {
        return api.post("/api/v1/orders/" + order.id + "/paypal/capture", Map.of("paypalOrderId", paypalId), order.token);
    }

    private static GatewayPayment captured(Order order, String paypalId) {
        return new GatewayPayment(paypalId, GatewayPayment.State.COMPLETED, null, "PAYER", "buyer@example.com",
                new GatewayCapture(id("CAP"), GatewayCapture.State.COMPLETED, TOTAL, order.id, null));
    }

    private void paypalRefunds(RefundStatus status) {
        doAnswer(call -> new GatewayRefund(id("REF"), status, call.getArgument(1), call.getArgument(3), null))
                .when(paymentGateway).refund(any(), any(), any(), any(), any());
    }

    private ApiClient.Response refund(Order order, String... amount) {
        Map<String, Object> body = new HashMap<>(Map.of("reason", "Customer request"));
        if (amount.length > 0) {
            body.put("amount", amount[0]);
        }
        return api.exchange(HttpMethod.POST, "/api/v1/admin/orders/" + order.id + "/refunds", body, admin,
                Map.of("Idempotency-Key", UUID.randomUUID().toString()));
    }

    private ApiClient.Response cancel(Order order) {
        return api.post("/api/v1/orders/" + order.id + "/cancel", Map.of("reason", "Ordered by mistake"), order.token);
    }

    private ApiClient.Response adminAction(Order order, String action, String token) {
        return api.post("/api/v1/admin/orders/" + order.id + "/" + action, Map.of("reason", "Checking the order"), token);
    }

    private ApiClient.Response override(Order order, String status, String token) {
        return api.post("/api/v1/admin/orders/" + order.id + "/status-override",
                Map.of("status", status, "reason", "Correcting a mistake"), token);
    }

    private JsonNode adminView(Order order) {
        return ok(api.get("/api/v1/admin/orders/" + order.id, admin)).json();
    }

    private static String path(Order order, String step) {
        return "/api/v1/warehouse/orders/" + order.id + "/" + step;
    }

    private ApiClient.Response work(Order order, String step, Object body, String token) {
        return api.post(path(order, step), body, token);
    }

    private String queue(String query) {
        return ok(api.get("/api/v1/warehouse/orders" + query, admin)).raw();
    }

    private String shipment(Order order) {
        return adminView(order).path("shipments").get(0).path("shipmentId").asText();
    }

    private ApiClient.Response track(String shipmentId, String status, String occurredAt, String token) {
        Map<String, Object> body = new HashMap<>(Map.of("status", status, "description", "Update " + status));
        body.put("occurredAt", occurredAt);
        return api.post("/api/v1/warehouse/shipments/" + shipmentId + "/tracking", body, token);
    }

    private static Map<String, Object> box(int grossWeightG) {
        return Map.of("boxName", "Box M", "lengthMm", 300, "widthMm", 200, "heightMm", 150, "grossWeightG", grossWeightG);
    }

    private static Map<String, Object> booking(String trackingNumber) {
        return Map.of("provider", "MANUAL", "carrier", "DHL Express", "trackingNumber", trackingNumber,
                "trackingUrl", "https://track.example.com/" + trackingNumber);
    }

    private void saveCompany(String iec) {
        ok(api.put("/api/v1/admin/company-settings", company(iec), admin));
    }

    private static Map<String, Object> company(String iec) {
        return new HashMap<>(Map.ofEntries(Map.entry("legalName", "Maa Annapurna Foods"),
                Map.entry("addressLine1", "Plot 12"), Map.entry("city", "Patna"), Map.entry("state", "Bihar"),
                Map.entry("postalCode", "800013"), Map.entry("countryCode", "IN"), Map.entry("phone", "+916122345678"),
                Map.entry("email", "export@example.com"), Map.entry("iec", iec), Map.entry("gstin", "10AABCU9603R1ZX"),
                Map.entry("fssaiLicenseNo", "10423010000123"), Map.entry("fdaRegistrationNo", "12345678901")));
    }

    private ApiClient.Response report(Order order, String type, int quantity, List<String> photoIds) {
        Map<String, Object> body = new HashMap<>(Map.of("type", type, "description", "There is a problem",
                "items", List.of(Map.of("variantId", order.variantId, "quantity", quantity))));
        body.put("photoIds", photoIds);
        return api.post("/api/v1/orders/" + order.id + "/issues", body, order.token);
    }

    private ApiClient.Response sizeExchange(Order order, String wantedVariantId) {
        Map<String, Object> line = new HashMap<>(Map.of("variantId", order.variantId, "quantity", 1));
        line.put("exchangeVariantId", wantedVariantId);
        return api.post("/api/v1/orders/" + order.id + "/issues", Map.of("type", "SIZE_EXCHANGE",
                "description", "Too small", "items", List.of(line)), order.token);
    }

    private String variant(CatalogFixtures catalog, CheckoutFixtures.Item item, String size, String price) {
        Map<String, Object> body = catalog.variantBody(item.sku() + "-" + size, null, price);
        body.put("size", size);
        ApiClient.Response created = api.post("/api/v1/admin/catalog/products/" + item.productId() + "/variants", body, admin);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        for (JsonNode variant : created.json().path("variants")) {
            if (variant.path("size").asText().equals(size)) {
                return variant.path("publicId").asText();
            }
        }
        throw new AssertionError("No variant " + size);
    }

    private ApiClient.Response upload(Order order, byte[] content, String token) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return "photo.png";
            }
        });
        ResponseEntity<String> response = restTemplate.exchange("/api/v1/orders/" + order.id + "/issue-photos",
                HttpMethod.POST, new HttpEntity<>(form, headers), String.class);
        return new ApiClient.Response(response, objectMapper.readTree(response.getBody()));
    }

    private ResponseEntity<byte[]> download(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), byte[].class);
    }

    private String pdf(String path, String token) {
        ResponseEntity<byte[]> response = download(path, token);
        assertThat(response.getStatusCode().value()).as(path).isEqualTo(200);
        assertThat(response.getHeaders().getFirst("Content-Type")).isEqualTo("application/pdf");
        try (PdfReader reader = new PdfReader(response.getBody())) {
            return new PdfTextExtractor(reader).getTextFromPage(1);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String find(JsonNode documents, String type) {
        for (JsonNode document : documents) {
            if (document.path("type").asText().equals(type)) {
                return document.path("publicId").asText();
            }
        }
        throw new AssertionError("No " + type + " in " + documents);
    }

    private static ApiClient.Response ok(ApiClient.Response response) {
        assertThat(response.status()).as(response.raw()).isIn(200, 201);
        return response;
    }

    private String status(Order order) {
        return jdbc.queryForObject("SELECT status FROM orders WHERE public_id = ?", String.class, order.id);
    }

    private String paymentStatus(Order order) {
        return jdbc.queryForObject("SELECT payment_status FROM orders WHERE public_id = ?", String.class, order.id);
    }

    private int stock(Order order, String column) {
        return jdbc.queryForObject("SELECT SUM(b." + column + ") FROM stock_batches b JOIN product_variants v "
                + "ON v.id = b.variant_id WHERE v.sku = ?", Integer.class, order.sku);
    }

    private static String id(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase(Locale.ROOT);
    }

    private static List<ApiClient.Response> together(int count, Callable<ApiClient.Response> call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        try {
            List<ApiClient.Response> responses = new ArrayList<>();
            for (Future<ApiClient.Response> future : pool.invokeAll(Collections.nCopies(count, call))) {
                responses.add(future.get());
            }
            return responses;
        } finally {
            pool.shutdownNow();
        }
    }

    private record Order(String token, String id, String number, String sku, String variantId) {
    }
}
