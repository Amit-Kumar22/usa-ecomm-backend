package com.biharibazaar.api.payment;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.outbox.OutboxDispatcher;
import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.notification.OrderEmail;
import com.biharibazaar.api.order.service.OrderExpiryService;
import com.biharibazaar.api.payment.domain.RefundStatus;
import com.biharibazaar.api.payment.gateway.GatewayCapture;
import com.biharibazaar.api.payment.gateway.GatewayEvent;
import com.biharibazaar.api.payment.gateway.GatewayOrder;
import com.biharibazaar.api.payment.gateway.GatewayPayment;
import com.biharibazaar.api.payment.gateway.GatewayRefund;
import com.biharibazaar.api.payment.gateway.PaymentGatewayException;
import com.biharibazaar.api.payment.service.PaymentEventProcessor;
import com.biharibazaar.api.payment.service.PaymentReconciler;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.InventoryFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Real database and application; only the calls to PayPal are replaced.
 */
class PaymentFlowIT extends AbstractIntegrationTest {

    private static final Money TOTAL = Money.ofMinor(7315, "USD");

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private OrderExpiryService expiry;
    @Autowired
    private InventoryReservationService reservations;
    @Autowired
    private PaymentReconciler reconciler;
    @Autowired
    private PaymentEventProcessor eventProcessor;
    @Autowired
    private OutboxDispatcher outbox;

    private final Map<String, GatewayEvent> events = new ConcurrentHashMap<>();
    private String admin;
    private CheckoutFixtures shop;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
        // Leftovers of other tests must not be picked up by the jobs called here.
        jdbc.update("UPDATE payments SET status = 'CANCELLED' WHERE status IN ('CREATED', 'APPROVED', 'PENDING')");
        jdbc.update("UPDATE refunds SET status = 'FAILED' WHERE status = 'PENDING'");
        jdbc.update("UPDATE payment_events SET next_attempt_at = NULL");
        jdbc.update("UPDATE outbox_events SET next_attempt_at = NULL");
        when(paymentGateway.createPayment(any(), anyString())).thenAnswer(call -> new GatewayPayment(id("PP"),
                GatewayPayment.State.CREATED, "https://paypal.test/approve", null, null, null));
        when(paymentGateway.verifyAndParseWebhook(any(), any())).thenAnswer(call ->
                events.get(new String(call.getArgument(1, byte[].class), StandardCharsets.UTF_8)));
        when(paymentGateway.parseVerifiedWebhook(anyString())).thenAnswer(call -> events.get(call.<String>getArgument(0)));
    }

    // ---------------------------------------------------------------- create

    @Test
    void createIsIdempotentAndANewAttemptReplacesTheOld() {
        Order order = order();
        String key = UUID.randomUUID().toString();
        ApiClient.Response first = create(order, key, "WEB");
        assertThat(first.status()).as(first.raw()).isEqualTo(200);
        assertThat(first.json().path("approveUrl").asText()).isEqualTo("https://paypal.test/approve");
        assertThat(create(order, key, "WEB").json()).isEqualTo(first.json());
        assertThat(create(order, key, "ANDROID").errorCode()).isEqualTo("IDEMPOTENCY_KEY_REUSED");

        ArgumentCaptor<GatewayOrder> sent = ArgumentCaptor.forClass(GatewayOrder.class);
        verify(paymentGateway, times(1)).createPayment(sent.capture(), anyString());
        assertThat(sent.getValue().total()).isEqualTo(TOTAL);
        assertThat(sent.getValue().tax()).isEqualTo(Money.ofMinor(1167, "USD"));
        assertThat(sent.getValue().reference()).isEqualTo(order.id);
        assertThat(sent.getValue().invoiceId()).isEqualTo(order.number);
        assertThat(sent.getValue().returnUrl()).isEqualTo("http://localhost:3000/payment/return");

        String second = create(order, UUID.randomUUID().toString(), "ANDROID").json().path("paypalOrderId").asText();
        String old = first.json().path("paypalOrderId").asText();
        assertThat(paymentStatus(old)).isEqualTo("CANCELLED/SUPERSEDED");
        assertThat(paymentStatus(second)).startsWith("CREATED");
        // The old PayPal tab can no longer take money.
        assertThat(capture(order, old).json().path("payment").path("status").asText()).isEqualTo("CANCELLED");
        verify(paymentGateway, never()).capturePayment(any(), any());

        String stranger = shop.customer();
        for (String path : List.of("paypal/create", "paypal/capture", "paypal/cancel")) {
            assertThat(api.exchange(HttpMethod.POST, "/api/v1/orders/" + order.id + "/" + path, Map.of("platform", "WEB"),
                    stranger, Map.of("Idempotency-Key", key)).status()).as(path).isEqualTo(404);
        }
        assertThat(api.get("/api/v1/orders/" + order.id + "/payment-status", stranger).status()).isEqualTo(404);
        assertThat(api.post("/api/v1/orders/" + order.id + "/paypal/create", Map.of("platform", "WEB"), order.token).status())
                .isEqualTo(400);
    }

    @Test
    void anUnansweredCreateIsRepeatedWithTheSameRequestIdAndARefusedOneIsNot() {
        Order order = order();
        String key = UUID.randomUUID().toString();
        when(paymentGateway.createPayment(any(), anyString())).thenThrow(failure(PaymentGatewayException.Kind.UNAVAILABLE))
                .thenReturn(new GatewayPayment(id("PP"), GatewayPayment.State.CREATED, null, null, null, null));
        assertThat(create(order, key, "WEB").errorCode()).isEqualTo("PAYMENT_GATEWAY_UNAVAILABLE");
        assertThat(create(order, key, "WEB").status()).isEqualTo(200);
        ArgumentCaptor<String> requestIds = ArgumentCaptor.forClass(String.class);
        verify(paymentGateway, times(2)).createPayment(any(), requestIds.capture());
        assertThat(requestIds.getAllValues().stream().distinct()).hasSize(1);

        Order refused = order();
        when(paymentGateway.createPayment(any(), anyString())).thenThrow(failure(PaymentGatewayException.Kind.REJECTED));
        for (int i = 0; i < 2; i++) {
            ApiClient.Response response = create(refused, key, "WEB");
            assertThat(response.status()).isEqualTo(502);
            assertThat(response.errorCode()).isEqualTo("PAYMENT_REJECTED");
        }
        verify(paymentGateway, times(3)).createPayment(any(), anyString());
    }

    // ---------------------------------------------------------------- capture

    @Test
    void aVerifiedCapturePaysTheOrderOnceAndSendsOneEmail() {
        Order order = order();
        String paypalId = start(order);
        paypalCaptures(order, paypalId, GatewayCapture.State.COMPLETED, TOTAL);

        for (int i = 0; i < 3; i++) {
            ApiClient.Response captured = capture(order, i == 2 ? null : paypalId);
            assertThat(captured.status()).as(captured.raw()).isEqualTo(200);
            assertThat(captured.json().path("orderStatus").asText()).isEqualTo("PAID");
            assertThat(captured.json().path("payment").path("status").asText()).isEqualTo("CAPTURED");
            assertThat(captured.json().path("payable").asBoolean()).isFalse();
        }
        verify(paymentGateway, times(1)).capturePayment(eq(paypalId), anyString());

        passDeadline(order);
        assertThat(reserved(order)).isEqualTo(2);
        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertThat(holdStatus(order)).isEqualTo("CONFIRMED");
        assertThat(create(order, UUID.randomUUID().toString(), "WEB").errorCode()).isEqualTo("ORDER_NOT_PAYABLE");
        assertThat(cancel(order, paypalId).json().path("orderStatus").asText()).isEqualTo("PAID");

        outbox.dispatchDue();
        outbox.dispatchDue();
        ArgumentCaptor<OrderEmail> email = ArgumentCaptor.forClass(OrderEmail.class);
        verify(notificationService, times(1)).sendOrderConfirmation(any(), email.capture());
        assertThat(email.getValue().orderNumber()).isEqualTo(order.number);
        assertThat(email.getValue().total()).isEqualTo("73.15 USD");
    }

    @Test
    void aWrongAmountCurrencyOrReferenceNeverPaysTheOrder() {
        Map<GatewayCapture, String> wrong = new LinkedHashMap<>();
        wrong.put(new GatewayCapture(id("CAP"), GatewayCapture.State.COMPLETED, Money.ofMinor(7314, "USD"), "ORDER", null),
                "AMOUNT_MISMATCH");
        wrong.put(new GatewayCapture(id("CAP"), GatewayCapture.State.COMPLETED, Money.ofMinor(7315, "EUR"), "ORDER", null),
                "AMOUNT_MISMATCH");
        wrong.put(new GatewayCapture(id("CAP"), GatewayCapture.State.COMPLETED, TOTAL, "another-order", null),
                "REFERENCE_MISMATCH");
        wrong.put(new GatewayCapture(id("CAP"), GatewayCapture.State.REFUNDED, TOTAL, "ORDER", null), "REFUNDED_IN_PAYPAL");
        wrong.forEach((capture, reason) -> {
            Order order = order();
            String paypalId = start(order);
            GatewayCapture actual = new GatewayCapture(capture.id(), capture.state(), capture.amount(),
                    "ORDER".equals(capture.reference()) ? order.id : capture.reference(), null);
            when(paymentGateway.capturePayment(eq(paypalId), anyString())).thenReturn(payment(paypalId, actual));

            assertThat(capture(order, paypalId).json().path("orderStatus").asText()).as(reason).isEqualTo("ON_HOLD");
            assertThat(reviewReason(order)).isEqualTo(reason);
            passDeadline(order);
            assertThat(reserved(order)).as("stock stays held").isEqualTo(2);
            assertThat(orderStatus(order)).isEqualTo("ON_HOLD");
        });
        outbox.dispatchDue();
        verify(notificationService, times(4)).sendOrderReviewAlert(
                argThat(recipient -> recipient.email().equals(BOOTSTRAP_ADMIN_EMAIL)), any(), anyString(), anyString());
        verify(notificationService, never()).sendOrderConfirmation(any(), any());
    }

    @Test
    void aPendingCaptureKeepsTheStockUntilPayPalDecides() {
        Order approvedLater = order();
        Order declinedLater = order();
        String first = start(approvedLater);
        String second = start(declinedLater);
        for (Map.Entry<Order, String> entry : Map.of(approvedLater, first, declinedLater, second).entrySet()) {
            paypalCaptures(entry.getKey(), entry.getValue(), GatewayCapture.State.PENDING, TOTAL);
            assertThat(capture(entry.getKey(), entry.getValue()).json().path("orderStatus").asText())
                    .isEqualTo("PAYMENT_PENDING_REVIEW");
            assertThat(create(entry.getKey(), UUID.randomUUID().toString(), "WEB").errorCode()).isEqualTo("ORDER_NOT_PAYABLE");
            passDeadline(entry.getKey());
            assertThat(reserved(entry.getKey())).isEqualTo(2);
        }

        GatewayPayment completed = paypalShows(approvedLater, first, GatewayCapture.State.COMPLETED);
        webhook(GatewayEvent.Type.CAPTURE_CHANGED, first, null, null);
        Awaitility.await().until(() -> orderStatus(approvedLater).equals("PAID"));
        // A late, older event must not undo anything.
        when(paymentGateway.getPaymentStatus(first)).thenReturn(payment(first, new GatewayCapture(completed.capture().id(),
                GatewayCapture.State.PENDING, TOTAL, approvedLater.id, null)));
        processed(webhook(GatewayEvent.Type.CAPTURE_CHANGED, first, null, null));
        assertThat(orderStatus(approvedLater)).isEqualTo("PAID");

        paypalShows(declinedLater, second, GatewayCapture.State.DECLINED);
        webhook(GatewayEvent.Type.CAPTURE_CHANGED, second, null, null);
        Awaitility.await().until(() -> orderStatus(declinedLater).equals("PENDING_PAYMENT"));
        assertThat(paymentStatus(second)).startsWith("FAILED");
        passDeadline(declinedLater);
        assertThat(orderStatus(declinedLater)).isEqualTo("EXPIRED");
        assertThat(reserved(declinedLater)).isZero();
    }

    @Test
    void declineCancelAndMissingApprovalLeaveTheOrderPayableAndTheStockSafe() {
        Order order = order();
        String notApproved = start(order);
        when(paymentGateway.capturePayment(eq(notApproved), anyString()))
                .thenThrow(failure(PaymentGatewayException.Kind.NOT_APPROVED));
        assertThat(capture(order, notApproved).errorCode()).isEqualTo("PAYMENT_NOT_APPROVED");
        assertThat(paymentStatus(notApproved)).startsWith("CREATED");
        assertThat(holdStatus(order)).isEqualTo("ACTIVE");

        for (int i = 0; i < 2; i++) {
            ApiClient.Response cancelled = cancel(order, notApproved);
            assertThat(cancelled.json().path("orderStatus").asText()).isEqualTo("PENDING_PAYMENT");
            assertThat(cancelled.json().path("payable").asBoolean()).isTrue();
        }
        // Approving a cancelled payment in an old tab must not take money.
        processed(webhook(GatewayEvent.Type.ORDER_APPROVED, notApproved, null, null));
        verify(paymentGateway, times(1)).capturePayment(eq(notApproved), anyString());

        String declined = start(order);
        when(paymentGateway.capturePayment(eq(declined), anyString())).thenThrow(new PaymentGatewayException(
                PaymentGatewayException.Kind.DECLINED, "INSTRUMENT_DECLINED", "declined"));
        assertThat(capture(order, declined).errorCode()).isEqualTo("PAYMENT_DECLINED");
        assertThat(paymentStatus(declined)).isEqualTo("FAILED/INSTRUMENT_DECLINED");

        String good = start(order);
        paypalCaptures(order, good, GatewayCapture.State.COMPLETED, TOTAL);
        assertThat(capture(order, good).json().path("orderStatus").asText()).isEqualTo("PAID");

        Order abandoned = order();
        String late = start(abandoned);
        cancel(abandoned, late);
        passDeadline(abandoned);
        assertThat(orderStatus(abandoned)).isEqualTo("EXPIRED");
        assertThat(reserved(abandoned)).isZero();
    }

    @Test
    void captureIsRefusedAfterTheDeadline() {
        Order order = order();
        String paypalId = start(order);
        jdbc.update("UPDATE orders SET payment_expires_at = '2020-01-01' WHERE public_id = ?", order.id);
        assertThat(capture(order, paypalId).errorCode()).isEqualTo("ORDER_NOT_PAYABLE");
        processed(webhook(GatewayEvent.Type.ORDER_APPROVED, paypalId, null, null));
        verify(paymentGateway, never()).capturePayment(any(), any());
    }

    @Test
    void simultaneousCapturesAskPayPalOnce() throws Exception {
        Order order = order();
        String paypalId = start(order);
        AtomicInteger calls = new AtomicInteger();
        when(paymentGateway.capturePayment(eq(paypalId), anyString())).thenAnswer(call -> {
            calls.incrementAndGet();
            Thread.sleep(400);
            return payment(paypalId, completed(order));
        });
        List<ApiClient.Response> responses = together(6, () -> capture(order, paypalId));
        assertThat(responses).allSatisfy(response -> {
            assertThat(response.status()).as(response.raw()).isEqualTo(200);
            boolean paid = response.json().path("orderStatus").asText().equals("PAID");
            assertThat(paid || response.json().path("confirming").asBoolean()).as(response.raw()).isTrue();
        });
        assertThat(calls).hasValue(1);
        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertThat(count("outbox_events WHERE event_type = 'ORDER_PAID' AND aggregate_id = '" + order.id + "'")).isEqualTo(1);
    }

    // ---------------------------------------------------------------- unknown results

    @Test
    void anUnknownCaptureResultKeepsTheStockPastTheDeadlineUntilItIsSettled() {
        Order taken = order();
        Order notTaken = order();
        String takenId = start(taken);
        String notTakenId = start(notTaken);
        when(paymentGateway.capturePayment(anyString(), anyString()))
                .thenThrow(failure(PaymentGatewayException.Kind.UNAVAILABLE));
        for (Map.Entry<Order, String> entry : Map.of(taken, takenId, notTaken, notTakenId).entrySet()) {
            ApiClient.Response unknown = capture(entry.getKey(), entry.getValue());
            assertThat(unknown.json().path("confirming").asBoolean()).as(unknown.raw()).isTrue();
            assertThat(create(entry.getKey(), UUID.randomUUID().toString(), "WEB").errorCode()).isEqualTo("PAYMENT_IN_PROGRESS");
            assertThat(cancel(entry.getKey(), entry.getValue()).errorCode()).isEqualTo("PAYMENT_IN_PROGRESS");
            passDeadline(entry.getKey());
            assertThat(orderStatus(entry.getKey())).isEqualTo("PENDING_PAYMENT");
            assertThat(reserved(entry.getKey())).isEqualTo(2);
        }

        paypalShows(taken, takenId, GatewayCapture.State.COMPLETED);
        when(paymentGateway.getPaymentStatus(notTakenId)).thenReturn(payment(notTakenId, null));
        // A capture that may still be running is left alone.
        reconcile();
        assertThat(orderStatus(taken)).isEqualTo("PAID");
        assertThat(paymentStatus(notTakenId)).startsWith("CREATED");
        assertThat(reserved(notTaken)).isEqualTo(2);

        jdbc.update("UPDATE orders SET capture_started_at = '2020-01-01' WHERE public_id = ?", notTaken.id);
        reconcile();
        assertThat(paymentStatus(notTakenId)).isEqualTo("CANCELLED/EXPIRED");
        passDeadline(notTaken);
        assertThat(orderStatus(notTaken)).isEqualTo("EXPIRED");
        assertThat(reserved(notTaken)).isZero();
        assertThat(reserved(taken)).isEqualTo(2);
    }

    @Test
    void aStaleCaptureIsTakenOverAndTheOldAttemptCannotUndoIt() {
        Order order = order();
        String paypalId = start(order);
        when(paymentGateway.capturePayment(eq(paypalId), anyString())).thenAnswer(first -> {
            // This attempt is so slow that another one takes over and succeeds. Then this one reports a decline.
            jdbc.update("UPDATE orders SET capture_started_at = '2020-01-01' WHERE public_id = ?", order.id);
            doAnswer(second -> payment(paypalId, completed(order))).when(paymentGateway)
                    .capturePayment(eq(paypalId), anyString());
            assertThat(capture(order, paypalId).json().path("orderStatus").asText()).isEqualTo("PAID");
            throw failure(PaymentGatewayException.Kind.DECLINED);
        });
        capture(order, paypalId);
        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertThat(paymentStatus(paypalId)).startsWith("CAPTURED");
        assertThat(holdStatus(order)).isEqualTo("CONFIRMED");
    }

    @Test
    void anUnusualRefusalIsCheckedBeforeItCountsAsAFailure() {
        Order captured = order();
        String capturedId = start(captured);
        when(paymentGateway.capturePayment(anyString(), anyString())).thenThrow(failure(PaymentGatewayException.Kind.REJECTED));
        paypalShows(captured, capturedId, GatewayCapture.State.COMPLETED);
        assertThat(capture(captured, capturedId).json().path("orderStatus").asText()).isEqualTo("PAID");

        Order unclear = order();
        String unclearId = start(unclear);
        when(paymentGateway.getPaymentStatus(unclearId)).thenThrow(failure(PaymentGatewayException.Kind.UNAVAILABLE));
        assertThat(capture(unclear, unclearId).json().path("confirming").asBoolean()).isTrue();

        Order refused = order();
        String refusedId = start(refused);
        when(paymentGateway.getPaymentStatus(refusedId)).thenReturn(payment(refusedId, null));
        assertThat(capture(refused, refusedId).errorCode()).isEqualTo("PAYMENT_DECLINED");
        assertThat(holdStatus(refused)).isEqualTo("ACTIVE");
    }

    @Test
    void reconciliationCapturesApprovedPaymentsAndCancelsLateOrUnknownOnes() {
        Order approved = order();
        String approvedId = start(approved);
        Order late = order();
        String lateId = start(late);
        Order gone = order();
        String goneId = start(gone);
        Order waiting = order();
        String waitingId = start(waiting);
        for (String approvedInPayPal : List.of(approvedId, lateId)) {
            when(paymentGateway.getPaymentStatus(approvedInPayPal)).thenReturn(new GatewayPayment(approvedInPayPal,
                    GatewayPayment.State.APPROVED, null, "PAYER", "buyer@example.com", null));
        }
        when(paymentGateway.getPaymentStatus(goneId)).thenThrow(failure(PaymentGatewayException.Kind.NOT_FOUND));
        when(paymentGateway.getPaymentStatus(waitingId)).thenReturn(payment(waitingId, null));
        paypalCaptures(approved, approvedId, GatewayCapture.State.COMPLETED, TOTAL);
        passDeadline(late);

        reconcile();

        assertThat(orderStatus(approved)).isEqualTo("PAID");
        assertThat(paymentStatus(lateId)).isEqualTo("CANCELLED/EXPIRED");
        assertThat(paymentStatus(goneId)).isEqualTo("CANCELLED/EXPIRED");
        assertThat(paymentStatus(waitingId)).startsWith("CREATED");
        verify(paymentGateway, times(1)).capturePayment(anyString(), anyString());
    }

    @Test
    void aPaymentAfterExpiryOrASecondPaymentIsFlaggedAndNeverShippedByMistake() {
        Order expired = order();
        String expiredId = start(expired);
        passDeadline(expired);
        assertThat(orderStatus(expired)).isEqualTo("EXPIRED");
        paypalShows(expired, expiredId, GatewayCapture.State.COMPLETED);
        processed(webhook(GatewayEvent.Type.CAPTURE_CHANGED, expiredId, null, null));
        assertThat(orderStatus(expired)).isEqualTo("ON_HOLD");
        assertThat(reviewReason(expired)).isEqualTo("PAID_AFTER_EXPIRY");
        assertThat(reserved(expired)).isZero();

        Order twice = order();
        String old = start(twice);
        String paid = start(twice);
        paypalCaptures(twice, paid, GatewayCapture.State.COMPLETED, TOTAL);
        capture(twice, paid);
        paypalShows(twice, old, GatewayCapture.State.COMPLETED);
        processed(webhook(GatewayEvent.Type.CAPTURE_CHANGED, old, null, null));
        assertThat(orderStatus(twice)).isEqualTo("PAID");
        assertThat(reviewReason(twice)).isEqualTo("DUPLICATE_PAYMENT");

        // Refunding the duplicate changes neither the order nor its stock.
        paypalRefunds(RefundStatus.COMPLETED);
        assertThat(refund(twice, UUID.randomUUID().toString(), null, null).status()).isEqualTo(400);
        ApiClient.Response refunded = refund(twice, UUID.randomUUID().toString(), null, publicId(old));
        assertThat(refunded.status()).as(refunded.raw()).isEqualTo(201);
        assertThat(paymentStatus(old)).startsWith("REFUNDED");
        assertThat(orderStatus(twice)).isEqualTo("PAID");
        assertThat(reserved(twice)).isEqualTo(2);
    }

    // ---------------------------------------------------------------- webhooks

    @Test
    void webhooksAreVerifiedStoredOnceAndProcessedOnce() {
        Order order = order();
        String paypalId = start(order);
        paypalCaptures(order, paypalId, GatewayCapture.State.COMPLETED, TOTAL);
        String body = webhookBody(GatewayEvent.Type.ORDER_APPROVED, paypalId, null, null);
        String eventId = events.get(body).id();

        for (int i = 0; i < 3; i++) {
            assertThat(post(body).status()).isEqualTo(200);
        }
        Awaitility.await().until(() -> orderStatus(order).equals("PAID"));
        assertThat(count("payment_events WHERE paypal_event_id = '" + eventId + "'")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT payload FROM payment_events WHERE paypal_event_id = ?", String.class, eventId))
                .isEqualTo(body);
        verify(paymentGateway, times(1)).capturePayment(anyString(), anyString());

        int before = count("payment_events");
        doThrow(failure(PaymentGatewayException.Kind.INVALID_WEBHOOK), failure(PaymentGatewayException.Kind.UNAVAILABLE),
                failure(PaymentGatewayException.Kind.NOT_CONFIGURED))
                .when(paymentGateway).verifyAndParseWebhook(any(), any());
        assertThat(post("{}").errorCode()).isEqualTo("WEBHOOK_REJECTED");
        assertThat(post("{}").status()).as("PayPal delivers it again").isEqualTo(503);
        assertThat(post("{}").status()).isEqualTo(503);
        assertThat(post("x".repeat(256 * 1024 + 1)).status()).isEqualTo(413);
        assertThat(count("payment_events")).isEqualTo(before);
    }

    @Test
    void simultaneousDeliveriesOfOneEventAreStoredOnce() throws Exception {
        String body = webhookBody(GatewayEvent.Type.OTHER, null, null, null);
        assertThat(together(6, () -> post(body))).allSatisfy(response ->
                assertThat(response.status()).as(response.raw()).isEqualTo(200));
        assertThat(count("payment_events WHERE paypal_event_id = '" + events.get(body).id() + "'")).isEqualTo(1);
    }

    @Test
    void anEventThatArrivesTooEarlyIsTriedAgainLater() {
        Order order = order();
        String paypalId = start(order);
        jdbc.update("UPDATE payments SET paypal_order_id = NULL WHERE paypal_order_id = ?", paypalId);
        paypalCaptures(order, paypalId, GatewayCapture.State.COMPLETED, TOTAL);
        String eventId = webhook(GatewayEvent.Type.ORDER_APPROVED, paypalId, null, null);
        Awaitility.await().until(() -> count("payment_events WHERE attempts = 1 AND processing_error LIKE "
                + "'PaymentNotReady%' AND paypal_event_id = '" + eventId + "'") == 1);

        jdbc.update("UPDATE payments SET paypal_order_id = ? WHERE order_id = (SELECT id FROM orders WHERE public_id = ?)",
                paypalId, order.id);
        eventProcessor.processDue(Instant.now().plusSeconds(3600));
        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertThat(count("payment_events WHERE processed_at IS NOT NULL AND paypal_event_id = '" + eventId + "'")).isEqualTo(1);
    }

    @Test
    void aChargebackPutsAPaidOrderOnHoldAndBlocksRefunds() {
        Order order = paidOrder();
        String captureId = captureId(order);
        processed(webhook(GatewayEvent.Type.CAPTURE_REVERSED, null, captureId, null));
        processed(webhook(GatewayEvent.Type.CAPTURE_REVERSED, null, captureId, null));
        assertThat(orderStatus(order)).isEqualTo("ON_HOLD");
        assertThat(reviewReason(order)).isEqualTo("CHARGEBACK");
        assertThat(count("outbox_events WHERE event_type = 'ORDER_REVIEW_REQUIRED' AND aggregate_id = '" + order.id + "'"))
                .isEqualTo(1);
        assertThat(refund(order, UUID.randomUUID().toString(), "1.00", null).errorCode()).isEqualTo("ORDER_NOT_REFUNDABLE");
    }

    // ---------------------------------------------------------------- refunds

    @Test
    void partialAndFullRefundsStayWithinTheLimitAndReturnUnshippedStock() {
        Order order = paidOrder();
        paypalRefunds(RefundStatus.COMPLETED);
        String key = UUID.randomUUID().toString();
        for (int i = 0; i < 2; i++) {
            ApiClient.Response partial = refund(order, key, "10.00", null);
            assertThat(partial.status()).as(partial.raw()).isEqualTo(201);
            assertThat(partial.json().path("status").asText()).isEqualTo("COMPLETED");
        }
        verify(paymentGateway, times(1)).refund(any(), any(), any(), any(), any());
        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertThat(orderPaymentStatus(order)).isEqualTo("PARTIALLY_REFUNDED");
        assertThat(reserved(order)).isEqualTo(2);
        assertThat(refund(order, key, "11.00", null).errorCode()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(refund(order, UUID.randomUUID().toString(), "63.16", null).errorCode()).isEqualTo("REFUND_LIMIT_EXCEEDED");
        assertThat(api.exchange(HttpMethod.POST, refundPath(order), Map.of("amount", "1.00"), admin,
                Map.of("Idempotency-Key", key)).status()).as("a reason is required").isEqualTo(400);

        ApiClient.Response rest = refund(order, UUID.randomUUID().toString(), null, null);
        assertThat(rest.json().path("amount").path("amount").asText()).isEqualTo("63.15");
        assertThat(orderStatus(order)).isEqualTo("REFUNDED");
        assertThat(reserved(order)).isZero();
        assertThat(refund(order, UUID.randomUUID().toString(), "0.01", null).errorCode()).isEqualTo("REFUND_LIMIT_EXCEEDED");

        outbox.dispatchDue();
        verify(notificationService).sendRefundIssued(any(), argThat(ref -> ref.orderNumber().equals(order.number)),
                anyString(), eq("10.00 USD"));
        verify(notificationService).sendRefundIssued(any(), argThat(ref -> ref.orderNumber().equals(order.number)),
                anyString(), eq("63.15 USD"));
    }

    @Test
    void aFullRefundDoesNotReturnShippedStock() {
        Order order = paidOrder();
        reservations.consume(order.number);
        int onHand = onHand(order);
        paypalRefunds(RefundStatus.COMPLETED);
        assertThat(refund(order, UUID.randomUUID().toString(), null, null).status()).isEqualTo(201);
        assertThat(orderStatus(order)).isEqualTo("REFUNDED");
        assertThat(onHand(order)).isEqualTo(onHand);
    }

    @Test
    void simultaneousRefundsNeverExceedTheCapturedAmount() throws Exception {
        Order order = paidOrder();
        paypalRefunds(RefundStatus.COMPLETED);
        List<ApiClient.Response> responses = together(5, () -> refund(order, UUID.randomUUID().toString(), "30.00", null));
        assertThat(responses.stream().filter(r -> r.status() == 201)).hasSize(2);
        assertThat(responses.stream().filter(r -> r.status() != 201))
                .allSatisfy(r -> assertThat(r.errorCode()).as(r.raw()).isEqualTo("REFUND_LIMIT_EXCEEDED"));
        assertThat(jdbc.queryForObject("SELECT SUM(amount_minor) FROM refunds r JOIN orders o ON o.id = r.order_id "
                + "WHERE o.public_id = ?", Long.class, order.id)).isEqualTo(6000);
    }

    @Test
    void anUnansweredRefundCountsAndIsNeverCountedTwice() {
        Order order = paidOrder();
        String captureId = captureId(order);
        when(paymentGateway.refund(any(), any(), any(), any(), any()))
                .thenThrow(failure(PaymentGatewayException.Kind.UNAVAILABLE));
        String key = UUID.randomUUID().toString();
        ApiClient.Response unanswered = refund(order, key, "50.00", null);
        assertThat(unanswered.status()).as(unanswered.raw()).isEqualTo(201);
        assertThat(unanswered.json().path("status").asText()).isEqualTo("PENDING");
        assertThat(refund(order, UUID.randomUUID().toString(), "50.00", null).errorCode()).isEqualTo("REFUND_LIMIT_EXCEEDED");
        String refundId = unanswered.json().path("publicId").asText();

        // Without our reference it cannot be matched yet, so it must wait instead of becoming a second refund.
        GatewayRefund withoutReference = new GatewayRefund(id("REF"), RefundStatus.COMPLETED, Money.ofMinor(5000, "USD"), null, null);
        String waiting = webhook(GatewayEvent.Type.CAPTURE_REFUNDED, null, captureId, withoutReference);
        Awaitility.await().until(() -> count("payment_events WHERE attempts = 1 AND paypal_event_id = '" + waiting + "'") == 1);
        assertThat(count("refunds r JOIN orders o ON o.id = r.order_id WHERE o.public_id = '" + order.id + "'")).isEqualTo(1);

        processed(webhook(GatewayEvent.Type.CAPTURE_REFUNDED, null, captureId, new GatewayRefund(withoutReference.id(),
                RefundStatus.COMPLETED, Money.ofMinor(5000, "USD"), refundId, null)));
        eventProcessor.processDue(Instant.now().plusSeconds(3600));
        processed(waiting);
        assertThat(count("refunds r JOIN orders o ON o.id = r.order_id WHERE o.public_id = '" + order.id + "'")).isEqualTo(1);
        assertThat(refund(order, key, "50.00", null).json().path("status").asText()).isEqualTo("COMPLETED");
        verify(paymentGateway, times(1)).refund(any(), any(), any(), any(), any());
        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertThat(orderPaymentStatus(order)).isEqualTo("PARTIALLY_REFUNDED");
    }

    @Test
    void refundsAreReconciledRejectedOrImportedFromTheDashboard() {
        Order order = paidOrder();
        when(paymentGateway.refund(any(), any(), any(), any(), any()))
                .thenThrow(failure(PaymentGatewayException.Kind.UNAVAILABLE));
        String refundId = refund(order, UUID.randomUUID().toString(), "5.00", null).json().path("publicId").asText();
        paypalRefunds(RefundStatus.PENDING);
        reconcile();
        verify(paymentGateway, times(2)).refund(any(), any(), any(), eq(refundId), eq(refundId));
        assertThat(orderStatus(order)).isEqualTo("PAID");
        when(paymentGateway.getRefundStatus(anyString())).thenAnswer(call -> new GatewayRefund(call.getArgument(0),
                RefundStatus.COMPLETED, Money.ofMinor(500, "USD"), refundId, null));
        reconcile();
        assertThat(orderStatus(order)).isEqualTo("PAID");
        assertThat(orderPaymentStatus(order)).isEqualTo("PARTIALLY_REFUNDED");

        when(paymentGateway.refund(any(), any(), any(), any(), any())).thenThrow(failure(PaymentGatewayException.Kind.REJECTED));
        assertThat(refund(order, UUID.randomUUID().toString(), "60.00", null).errorCode()).isEqualTo("REFUND_REJECTED");

        processed(webhook(GatewayEvent.Type.CAPTURE_REFUNDED, null, captureId(order),
                new GatewayRefund(id("REF"), RefundStatus.COMPLETED, Money.ofMinor(6815, "USD"), null, null)));
        assertThat(orderStatus(order)).isEqualTo("REFUNDED");
        assertThat(reserved(order)).isZero();
        JsonNode payment = api.get("/api/v1/admin/payments?orderNumber=" + order.number, admin).json().path("content").get(0);
        assertThat(payment.path("refundedAmount").path("amount").asText()).isEqualTo("73.15");
        assertThat(payment.path("refunds")).extracting(r -> r.path("requestedBy").asText()).contains("PAYPAL");
    }

    // ---------------------------------------------------------------- admin and outbox

    @Test
    void adminsCanSearchPaymentsAndNobodyElseCanSearchOrRefund() {
        Order order = paidOrder();
        String captureId = captureId(order);
        for (String query : List.of("orderNumber=" + order.number.toLowerCase(Locale.ROOT), "paypalId=" + captureId,
                "status=CAPTURED&paypalId=" + captureId + "&from=2020-01-01T00:00:00Z&to=2100-01-01T00:00:00Z")) {
            JsonNode page = api.get("/api/v1/admin/payments?" + query, admin).json();
            assertThat(page.path("totalElements").asInt()).as(query).isEqualTo(1);
            assertThat(page.path("content").get(0).path("orderStatus").asText()).isEqualTo("PAID");
        }
        assertThat(api.get("/api/v1/admin/payments?to=2020-01-01T00:00:00Z", admin).json().path("totalElements").asInt()).isZero();
        assertThat(api.get("/api/v1/admin/payments?sort=payerEmail", admin).status()).isEqualTo(400);

        String support = new InventoryFixtures(api, admin).staffToken("SUPPORT");
        for (String token : List.of(order.token, support)) {
            assertThat(api.get("/api/v1/admin/payments", token).status()).isEqualTo(403);
            assertThat(api.exchange(HttpMethod.POST, refundPath(order), Map.of("reason", "x"), token,
                    Map.of("Idempotency-Key", UUID.randomUUID().toString())).status()).isEqualTo(403);
        }
        verify(paymentGateway, never()).refund(any(), any(), any(), any(), any());
    }

    @Test
    void anOutboxEventIsDeliveredAgainAfterAFailure() {
        Order order = paidOrder();
        doThrow(new IllegalStateException("mail is down")).doNothing().when(notificationService)
                .sendOrderConfirmation(any(), any());
        outbox.dispatchDue();
        String event = "outbox_events WHERE event_type = 'ORDER_PAID' AND aggregate_id = '" + order.id + "'";
        assertThat(count(event + " AND published_at IS NULL AND attempts = 1")).isEqualTo(1);
        outbox.dispatchDue();
        verify(notificationService, times(1)).sendOrderConfirmation(any(), any());

        jdbc.update("UPDATE outbox_events SET next_attempt_at = '2020-01-01' WHERE aggregate_id = ?", order.id);
        outbox.dispatchDue();
        assertThat(count(event + " AND published_at IS NOT NULL")).isEqualTo(1);
        verify(notificationService, times(2)).sendOrderConfirmation(any(), any());
    }

    // ---------------------------------------------------------------- helpers

    private Order order() {
        String token = shop.customer();
        String addressId = shop.address(token, "NJ", "08817");
        CheckoutFixtures.Item item = shop.item("12.99", 10);
        shop.add(token, item, 2);
        ApiClient.Response placed = api.exchange(HttpMethod.POST, "/api/v1/orders", Map.of("addressId", addressId,
                "serviceLevel", "STANDARD", "expectedTotal", "73.15"), token,
                Map.of("Idempotency-Key", UUID.randomUUID().toString()));
        assertThat(placed.status()).as(placed.raw()).isEqualTo(201);
        return new Order(token, placed.json().path("publicId").asText(), placed.json().path("orderNumber").asText(), item.sku());
    }

    private Order paidOrder() {
        Order order = order();
        String paypalId = start(order);
        paypalCaptures(order, paypalId, GatewayCapture.State.COMPLETED, TOTAL);
        assertThat(capture(order, paypalId).json().path("orderStatus").asText()).isEqualTo("PAID");
        return order;
    }

    private String start(Order order) {
        ApiClient.Response created = create(order, UUID.randomUUID().toString(), "WEB");
        assertThat(created.status()).as(created.raw()).isEqualTo(200);
        return created.json().path("paypalOrderId").asText();
    }

    private ApiClient.Response create(Order order, String key, String platform) {
        return api.exchange(HttpMethod.POST, "/api/v1/orders/" + order.id + "/paypal/create", Map.of("platform", platform),
                order.token, Map.of("Idempotency-Key", key));
    }

    private ApiClient.Response capture(Order order, String paypalId) {
        return api.post("/api/v1/orders/" + order.id + "/paypal/capture",
                paypalId == null ? null : Map.of("paypalOrderId", paypalId), order.token);
    }

    private ApiClient.Response cancel(Order order, String paypalId) {
        return api.post("/api/v1/orders/" + order.id + "/paypal/cancel", Map.of("paypalOrderId", paypalId), order.token);
    }

    private ApiClient.Response refund(Order order, String key, String amount, String paymentId) {
        Map<String, Object> body = new HashMap<>(Map.of("reason", "Customer request"));
        body.put("amount", amount);
        body.put("paymentId", paymentId);
        return api.exchange(HttpMethod.POST, refundPath(order), body, admin, Map.of("Idempotency-Key", key));
    }

    private static String refundPath(Order order) {
        return "/api/v1/admin/orders/" + order.id + "/refunds";
    }

    private void paypalCaptures(Order order, String paypalId, GatewayCapture.State state, Money amount) {
        GatewayPayment result = payment(paypalId, new GatewayCapture(id("CAP"), state, amount, order.id, null));
        doAnswer(call -> result).when(paymentGateway).capturePayment(eq(paypalId), anyString());
    }

    private GatewayPayment paypalShows(Order order, String paypalId, GatewayCapture.State state) {
        GatewayPayment result = payment(paypalId, new GatewayCapture(id("CAP"), state, TOTAL, order.id, null));
        doAnswer(call -> result).when(paymentGateway).getPaymentStatus(paypalId);
        return result;
    }

    private void paypalRefunds(RefundStatus status) {
        doAnswer(call -> new GatewayRefund(id("REF"), status, call.getArgument(1), call.getArgument(3), null))
                .when(paymentGateway).refund(any(), any(), any(), any(), any());
    }

    private static GatewayCapture completed(Order order) {
        return new GatewayCapture(id("CAP"), GatewayCapture.State.COMPLETED, TOTAL, order.id, null);
    }

    private static GatewayPayment payment(String paypalId, GatewayCapture capture) {
        return new GatewayPayment(paypalId, capture == null ? GatewayPayment.State.CREATED : GatewayPayment.State.COMPLETED,
                null, "PAYER", "buyer@example.com", capture);
    }

    private static PaymentGatewayException failure(PaymentGatewayException.Kind kind) {
        return new PaymentGatewayException(kind, kind.name(), "test");
    }

    private String webhookBody(GatewayEvent.Type type, String paypalId, String captureId, GatewayRefund refund) {
        GatewayEvent event = new GatewayEvent(id("WH"), type, type.name(), null, paypalId, captureId, refund);
        String body = "{ \"id\": \"" + event.id() + "\",  \"note\": \"ठेकुआ\" }";
        events.put(body, event);
        return body;
    }

    /** Delivers an event and returns its id. */
    private String webhook(GatewayEvent.Type type, String paypalId, String captureId, GatewayRefund refund) {
        String body = webhookBody(type, paypalId, captureId, refund);
        ApiClient.Response response = post(body);
        assertThat(response.status()).as(response.raw()).isEqualTo(200);
        return events.get(body).id();
    }

    private ApiClient.Response post(String body) {
        return api.exchange(HttpMethod.POST, "/api/v1/payments/webhook/paypal", body.getBytes(StandardCharsets.UTF_8), null);
    }

    private void processed(String eventId) {
        Awaitility.await().until(() -> count("payment_events WHERE processed_at IS NOT NULL AND paypal_event_id = '"
                + eventId + "'") == 1);
    }

    private void reconcile() {
        reconciler.reconcile(Instant.now().plusSeconds(600));
    }

    /** Moves the order past its deadline and runs both expiry jobs. */
    private void passDeadline(Order order) {
        jdbc.update("UPDATE orders SET payment_expires_at = '2020-01-01' WHERE public_id = ?", order.id);
        jdbc.update("UPDATE inventory_reservations SET expires_at = '2020-01-01' WHERE order_reference = ? "
                + "AND status = 'ACTIVE'", order.number);
        reservations.releaseExpired(Instant.now());
        expiry.expireDue(Instant.now());
    }

    private String orderStatus(Order order) {
        return jdbc.queryForObject("SELECT status FROM orders WHERE public_id = ?", String.class, order.id);
    }

    private String orderPaymentStatus(Order order) {
        return jdbc.queryForObject("SELECT payment_status FROM orders WHERE public_id = ?", String.class, order.id);
    }

    private String reviewReason(Order order) {
        return jdbc.queryForObject("SELECT review_reason FROM orders WHERE public_id = ?", String.class, order.id);
    }

    private String paymentStatus(String paypalId) {
        return jdbc.queryForObject("SELECT CONCAT(status, '/', COALESCE(failure_reason, '')) FROM payments "
                + "WHERE paypal_order_id = ?", String.class, paypalId);
    }

    private String publicId(String paypalId) {
        return jdbc.queryForObject("SELECT public_id FROM payments WHERE paypal_order_id = ?", String.class, paypalId);
    }

    private String captureId(Order order) {
        return jdbc.queryForObject("SELECT p.paypal_capture_id FROM payments p JOIN orders o ON o.id = p.order_id "
                + "WHERE o.public_id = ? AND p.settles_order", String.class, order.id);
    }

    private String holdStatus(Order order) {
        return jdbc.queryForObject("SELECT DISTINCT status FROM inventory_reservations WHERE order_reference = ?",
                String.class, order.number);
    }

    private int reserved(Order order) {
        return stock(order, "qty_reserved");
    }

    private int onHand(Order order) {
        return stock(order, "qty_available");
    }

    private int stock(Order order, String column) {
        return jdbc.queryForObject("SELECT SUM(b." + column + ") FROM stock_batches b JOIN product_variants v "
                + "ON v.id = b.variant_id WHERE v.sku = ?", Integer.class, order.sku);
    }

    private int count(String from) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + from, Integer.class);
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

    private record Order(String token, String id, String number, String sku) {
    }
}
