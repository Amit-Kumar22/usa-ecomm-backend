package com.biharibazaar.api.payment.gateway;

import com.biharibazaar.api.common.money.Money;

/**
 * @param reference our order publicId as stored by the provider; null if missing
 * @param reason    why it is pending or was declined, if known
 */
public record GatewayCapture(String id, State state, Money amount, String reference, String reason) {

    public enum State {
        COMPLETED,
        PENDING,
        DECLINED,
        FAILED,
        REFUNDED,
        PARTIALLY_REFUNDED
    }
}
