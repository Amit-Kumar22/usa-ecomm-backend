package com.biharibazaar.api.payment.gateway;

/**
 * A payment as the provider sees it.
 *
 * @param approveUrl where the customer approves it; null when no longer needed
 * @param capture    null until a capture was attempted
 */
public record GatewayPayment(String gatewayOrderId, State state, String approveUrl, String payerId, String payerEmail,
                             GatewayCapture capture) {

    public enum State {
        /** Waiting for the customer. */
        CREATED,
        APPROVED,
        COMPLETED,
        VOIDED
    }

    /** Leaves out the payer's email. */
    @Override
    public String toString() {
        return "GatewayPayment[gatewayOrderId=" + gatewayOrderId + ", state=" + state + ", capture=" + capture + "]";
    }
}
