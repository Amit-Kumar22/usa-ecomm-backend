package com.biharibazaar.api.payment.gateway.paypal;

import com.biharibazaar.api.payment.gateway.GatewayEvent;
import com.biharibazaar.api.payment.gateway.GatewayRefund;
import com.biharibazaar.api.payment.gateway.PaymentGatewayException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;

/**
 * Verifies and reads PayPal webhooks.
 */
class PayPalWebhooks {

    /** Our request header names and the matching fields of PayPal's verification request. */
    private static final Map<String, String> SIGNATURE_HEADERS = Map.of(
            "paypal-transmission-id", "transmission_id",
            "paypal-transmission-time", "transmission_time",
            "paypal-transmission-sig", "transmission_sig",
            "paypal-cert-url", "cert_url",
            "paypal-auth-algo", "auth_algo");
    private static final int MAX_HEADER_LENGTH = 2048;
    private static final java.util.regex.Pattern CAPTURE_LINK =
            java.util.regex.Pattern.compile("/v2/payments/captures/([A-Za-z0-9]+)$");

    private final PayPalClient client;
    private final String webhookId;
    private final ObjectMapper objectMapper;

    PayPalWebhooks(PayPalClient client, String webhookId, ObjectMapper objectMapper) {
        this.client = client;
        this.webhookId = webhookId;
        // Strict, so that we cannot read a body differently from how PayPal verified it.
        this.objectMapper = objectMapper.copy()
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    }

    GatewayEvent verifyAndParse(Map<String, String> headers, byte[] rawBody) {
        if (webhookId == null || webhookId.isBlank()) {
            throw new PaymentGatewayException(PaymentGatewayException.Kind.NOT_CONFIGURED, "WEBHOOK_ID_MISSING",
                    "PAYPAL_WEBHOOK_ID is not set");
        }
        ObjectNode verification = objectMapper.createObjectNode();
        SIGNATURE_HEADERS.forEach((header, field) -> {
            String value = headers.get(header);
            if (value == null || value.isBlank() || value.length() > MAX_HEADER_LENGTH) {
                throw invalid("Missing or invalid header " + header);
            }
            verification.put(field, value);
        });
        verification.put("webhook_id", webhookId);
        String raw = decode(rawBody);
        GatewayEvent event = parse(raw);

        // PayPal checks the event text itself. Writing it again from parsed JSON could change it.
        String prefix = verification.toString();
        String body = prefix.substring(0, prefix.length() - 1) + ",\"webhook_event\":" + raw + "}";
        PayPalMessages.VerificationResponse result = client.postRaw(body, PayPalMessages.VerificationResponse.class,
                "/v1/notifications/verify-webhook-signature");
        if (!"SUCCESS".equals(result.verificationStatus())) {
            throw invalid("PayPal did not confirm the signature");
        }
        return event;
    }

    GatewayEvent parse(String payload) {
        JsonNode root;
        try {
            root = objectMapper.readTree(payload);
        } catch (JsonProcessingException ex) {
            throw invalid("The body is not valid JSON");
        }
        String id = text(root, "id");
        String providerType = text(root, "event_type");
        JsonNode resource = root == null ? null : root.path("resource");
        if (id == null || id.length() > 64 || providerType == null || providerType.length() > 64
                || !resource.isObject()) {
            throw invalid("The body is not a PayPal event");
        }
        String resourceId = text(resource, "id");
        String orderId = text(resource.path("supplementary_data").path("related_ids"), "order_id");
        return switch (providerType) {
            case "CHECKOUT.ORDER.APPROVED" ->
                    event(id, GatewayEvent.Type.ORDER_APPROVED, providerType, resourceId, resourceId, null, null);
            case "PAYMENT.CAPTURE.COMPLETED", "PAYMENT.CAPTURE.PENDING", "PAYMENT.CAPTURE.DENIED",
                 "PAYMENT.CAPTURE.DECLINED" ->
                    event(id, GatewayEvent.Type.CAPTURE_CHANGED, providerType, resourceId, orderId, resourceId, null);
            case "PAYMENT.CAPTURE.REFUNDED" -> event(id, GatewayEvent.Type.CAPTURE_REFUNDED, providerType, resourceId,
                    orderId, linkedCapture(resource), refund(resource));
            case "PAYMENT.CAPTURE.REVERSED" -> {
                // The resource is either the capture itself or a refund that links to it.
                String linked = linkedCapture(resource);
                yield event(id, GatewayEvent.Type.CAPTURE_REVERSED, providerType, resourceId, orderId,
                        linked == null ? resourceId : linked, null);
            }
            default -> event(id, GatewayEvent.Type.OTHER, providerType, resourceId, null, null, null);
        };
    }

    private GatewayRefund refund(JsonNode resource) {
        try {
            return PayPalPaymentGateway.toRefund(objectMapper.treeToValue(resource, PayPalMessages.Refund.class));
        } catch (JsonProcessingException ex) {
            throw invalid("The refund could not be read");
        }
    }

    private static String linkedCapture(JsonNode resource) {
        for (JsonNode link : resource.path("links")) {
            Matcher matcher = CAPTURE_LINK.matcher(link.path("href").asText());
            if ("up".equals(link.path("rel").asText()) && matcher.find()) {
                return matcher.group(1);
            }
        }
        return null;
    }

    private static GatewayEvent event(String id, GatewayEvent.Type type, String providerType, String resourceId,
                                      String orderId, String captureId, GatewayRefund refund) {
        return new GatewayEvent(id, type, providerType,
                resourceId != null && resourceId.length() > 64 ? null : resourceId, orderId, captureId, refund);
    }

    private static String decode(byte[] rawBody) {
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(rawBody)).toString();
        } catch (CharacterCodingException ex) {
            throw invalid("The body is not valid UTF-8");
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || !value.isTextual() || value.asText().isBlank() ? null : value.asText();
    }

    private static PaymentGatewayException invalid(String message) {
        return new PaymentGatewayException(PaymentGatewayException.Kind.INVALID_WEBHOOK, "INVALID_WEBHOOK", message);
    }
}
