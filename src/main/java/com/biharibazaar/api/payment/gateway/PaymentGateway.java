package com.biharibazaar.api.payment.gateway;

import com.biharibazaar.api.common.money.Money;

import java.util.Map;

/**
 * A payment provider. Order and payment logic uses only this interface and its records. Calls go over the
 * network, so never make them inside a database transaction.
 *
 * <p>Every method can throw {@link PaymentGatewayException}. Request ids make repeated calls safe: the
 * provider carries out the same request id only once.
 */
public interface PaymentGateway {

    /**
     * @throws PaymentGatewayException NOT_CONFIGURED when credentials are missing
     */
    void requireConfigured();

    GatewayPayment createPayment(GatewayOrder order, String requestId);

    /**
     * Takes the money for an approved payment. If it was already captured, returns that capture.
     */
    GatewayPayment capturePayment(String gatewayOrderId, String requestId);

    GatewayPayment getPaymentStatus(String gatewayOrderId);

    /**
     * @param reason    shown to the customer
     * @param reference our refund id, returned in {@link GatewayRefund#reference()}
     */
    GatewayRefund refund(String captureId, Money amount, String reason, String reference, String requestId);

    GatewayRefund getRefundStatus(String gatewayRefundId);

    /**
     * Checks that the provider really sent this webhook, then reads it.
     *
     * @param headers by lower-case name
     * @throws PaymentGatewayException INVALID_WEBHOOK when it is not genuine
     */
    GatewayEvent verifyAndParseWebhook(Map<String, String> headers, byte[] rawBody);

    /**
     * Reads a webhook that was verified before it was stored.
     */
    GatewayEvent parseVerifiedWebhook(String payload);
}
