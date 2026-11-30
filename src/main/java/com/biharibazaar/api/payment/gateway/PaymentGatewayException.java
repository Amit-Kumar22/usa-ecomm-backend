package com.biharibazaar.api.payment.gateway;

import lombok.Getter;

/**
 * A failed provider call. The message holds only status codes, error names and provider ids, so it is
 * safe to log.
 */
@Getter
public class PaymentGatewayException extends RuntimeException {

    private final Kind kind;

    /** The provider's error name, e.g. {@code INSTRUMENT_DECLINED}. */
    private final String issue;

    public PaymentGatewayException(Kind kind, String issue, String message) {
        super(message);
        this.kind = kind;
        this.issue = issue;
    }

    public PaymentGatewayException(Kind kind, String issue, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.issue = issue;
    }

    public enum Kind {
        /** No usable answer. The request may or may not have been carried out. */
        UNAVAILABLE,
        /** Refused; nothing was carried out. */
        REJECTED,
        /** The customer's payment method was refused. */
        DECLINED,
        /** The customer has not approved the payment yet. */
        NOT_APPROVED,
        NOT_FOUND,
        NOT_CONFIGURED,
        INVALID_WEBHOOK
    }
}
