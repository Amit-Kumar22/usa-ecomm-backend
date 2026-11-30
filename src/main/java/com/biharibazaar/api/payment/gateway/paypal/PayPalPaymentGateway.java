package com.biharibazaar.api.payment.gateway.paypal;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.payment.config.PaymentProperties;
import com.biharibazaar.api.payment.domain.RefundStatus;
import com.biharibazaar.api.payment.gateway.GatewayCapture;
import com.biharibazaar.api.payment.gateway.GatewayEvent;
import com.biharibazaar.api.payment.gateway.GatewayOrder;
import com.biharibazaar.api.payment.gateway.GatewayPayment;
import com.biharibazaar.api.payment.gateway.GatewayRefund;
import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.biharibazaar.api.payment.gateway.PaymentGatewayException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.util.List;
import java.util.Map;

/**
 * PayPal Checkout through the Orders v2, Payments v2 and Webhooks REST APIs.
 */
@Slf4j
public class PayPalPaymentGateway implements PaymentGateway {

    private static final int MAX_NOTE_LENGTH = 255;

    private final PaymentProperties.PayPal properties;
    private final PayPalClient client;
    private final PayPalWebhooks webhooks;

    /**
     * @param http configured with the PayPal base URL and timeouts
     */
    public PayPalPaymentGateway(RestClient http, PaymentProperties.PayPal properties, ObjectMapper objectMapper, Clock clock) {
        this.properties = properties;
        this.client = new PayPalClient(http, properties, objectMapper, clock);
        this.webhooks = new PayPalWebhooks(client, properties.webhookId(), objectMapper);
    }

    @Override
    public void requireConfigured() {
        if (!properties.hasCredentials()) {
            throw new PaymentGatewayException(PaymentGatewayException.Kind.NOT_CONFIGURED, "CREDENTIALS_MISSING",
                    "PAYPAL_CLIENT_ID and PAYPAL_CLIENT_SECRET are not set");
        }
    }

    @Override
    public GatewayPayment createPayment(GatewayOrder order, String requestId) {
        requireConfigured();
        GatewayPayment payment = toPayment(client.post(PayPalOrderFactory.create(order, properties.brandName()), requestId,
                PayPalMessages.Order.class, "/v2/checkout/orders"));
        log.info("PayPal order {} created for {}", payment.gatewayOrderId(), order.invoiceId());
        return payment;
    }

    @Override
    public GatewayPayment capturePayment(String gatewayOrderId, String requestId) {
        requireConfigured();
        GatewayPayment payment;
        try {
            payment = toPayment(client.post(null, requestId, PayPalMessages.Order.class,
                    "/v2/checkout/orders/{id}/capture", gatewayOrderId));
        } catch (PaymentGatewayException ex) {
            if (!"ORDER_ALREADY_CAPTURED".equals(ex.getIssue())) {
                throw ex;
            }
            return getPaymentStatus(gatewayOrderId);
        }
        if (payment.capture() != null && payment.capture().reference() == null) {
            // Without our reference the capture cannot be checked, so read the full order.
            payment = getPaymentStatus(gatewayOrderId);
        }
        log.info("PayPal order {} capture: {}", gatewayOrderId, payment.capture());
        return payment;
    }

    @Override
    public GatewayPayment getPaymentStatus(String gatewayOrderId) {
        requireConfigured();
        return toPayment(client.get(PayPalMessages.Order.class, "/v2/checkout/orders/{id}", gatewayOrderId));
    }

    @Override
    public GatewayRefund refund(String captureId, Money amount, String reason, String reference, String requestId) {
        requireConfigured();
        String note = reason.replaceAll("\\s+", " ").strip();
        GatewayRefund refund = toRefund(client.post(new PayPalMessages.RefundRequest(PayPalMessages.Amount.of(amount),
                        reference, note.length() <= MAX_NOTE_LENGTH ? note : note.substring(0, MAX_NOTE_LENGTH)), requestId,
                PayPalMessages.Refund.class, "/v2/payments/captures/{id}/refund", captureId));
        log.info("PayPal refund {} of capture {}: {}", refund.id(), captureId, refund.status());
        return refund;
    }

    @Override
    public GatewayRefund getRefundStatus(String gatewayRefundId) {
        requireConfigured();
        return toRefund(client.get(PayPalMessages.Refund.class, "/v2/payments/refunds/{id}", gatewayRefundId));
    }

    @Override
    public GatewayEvent verifyAndParseWebhook(Map<String, String> headers, byte[] rawBody) {
        requireConfigured();
        return webhooks.verifyAndParse(headers, rawBody);
    }

    @Override
    public GatewayEvent parseVerifiedWebhook(String payload) {
        return webhooks.parse(payload);
    }

    private static GatewayPayment toPayment(PayPalMessages.Order order) {
        if (order.id() == null || order.status() == null) {
            throw unreadable("order");
        }
        GatewayPayment.State state = switch (order.status()) {
            case "CREATED", "SAVED", "PAYER_ACTION_REQUIRED" -> GatewayPayment.State.CREATED;
            case "APPROVED" -> GatewayPayment.State.APPROVED;
            case "COMPLETED" -> GatewayPayment.State.COMPLETED;
            case "VOIDED" -> GatewayPayment.State.VOIDED;
            default -> throw unreadable("order status");
        };
        String approveUrl = order.links() == null ? null : order.links().stream()
                .filter(link -> "payer-action".equals(link.rel()) || "approve".equals(link.rel()))
                .map(PayPalMessages.Link::href).findFirst().orElse(null);
        PayPalMessages.PayPalWallet wallet = order.paymentSource() == null ? null : order.paymentSource().paypal();
        String payerId = order.payer() != null ? order.payer().payerId() : wallet != null ? wallet.accountId() : null;
        String payerEmail = order.payer() != null ? order.payer().emailAddress() : wallet != null ? wallet.emailAddress() : null;
        return new GatewayPayment(order.id(), state, approveUrl, payerId, payerEmail, capture(order));
    }

    private static GatewayCapture capture(PayPalMessages.Order order) {
        if (order.purchaseUnits() == null || order.purchaseUnits().isEmpty()) {
            return null;
        }
        PayPalMessages.PurchaseUnit unit = order.purchaseUnits().getFirst();
        if (unit.payments() == null || unit.payments().captures() == null || unit.payments().captures().isEmpty()) {
            return null;
        }
        List<PayPalMessages.Capture> captures = unit.payments().captures();
        // With intent CAPTURE there is one, but money that was taken always counts before a failed attempt.
        PayPalMessages.Capture capture = captures.stream()
                .filter(c -> !"DECLINED".equals(c.status()) && !"FAILED".equals(c.status()))
                .findFirst().orElse(captures.getLast());
        if (capture.id() == null || capture.status() == null || capture.amount() == null) {
            throw unreadable("capture");
        }
        try {
            return new GatewayCapture(capture.id(), GatewayCapture.State.valueOf(capture.status()), capture.amount().toMoney(),
                    capture.customId() != null ? capture.customId() : unit.customId(),
                    capture.statusDetails() == null ? null : capture.statusDetails().reason());
        } catch (IllegalArgumentException ex) {
            throw unreadable("capture");
        }
    }

    static GatewayRefund toRefund(PayPalMessages.Refund refund) {
        if (refund.id() == null || refund.status() == null || refund.amount() == null) {
            throw unreadable("refund");
        }
        try {
            return new GatewayRefund(refund.id(), RefundStatus.valueOf(refund.status()), refund.amount().toMoney(),
                    refund.customId(), refund.statusDetails() == null ? null : refund.statusDetails().reason());
        } catch (IllegalArgumentException ex) {
            throw unreadable("refund");
        }
    }

    private static PaymentGatewayException unreadable(String what) {
        return new PaymentGatewayException(PaymentGatewayException.Kind.UNAVAILABLE, "UNREADABLE_RESPONSE",
                "PayPal sent an unexpected " + what);
    }
}
