package com.biharibazaar.api.payment.gateway;

/**
 * A genuine webhook event.
 *
 * @param gatewayOrderId null if the event does not say
 * @param captureId      null if the event is not about a capture
 * @param refund         only for {@link Type#CAPTURE_REFUNDED}
 */
public record GatewayEvent(String id, Type type, String providerType, String resourceId, String gatewayOrderId,
                           String captureId, GatewayRefund refund) {

    public enum Type {
        ORDER_APPROVED,
        /** A capture was completed, declined or is pending. The current state must be read from the provider. */
        CAPTURE_CHANGED,
        CAPTURE_REFUNDED,
        CAPTURE_REVERSED,
        /** Stored for the record but not acted on. */
        OTHER
    }
}
