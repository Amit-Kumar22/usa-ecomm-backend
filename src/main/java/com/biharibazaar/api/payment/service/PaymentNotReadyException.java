package com.biharibazaar.api.payment.service;

/**
 * A webhook cannot be processed yet, usually because it arrived before the change it depends on. It is
 * tried again later.
 */
public class PaymentNotReadyException extends RuntimeException {

    public PaymentNotReadyException(String message) {
        super(message);
    }
}
