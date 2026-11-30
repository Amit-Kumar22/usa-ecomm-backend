package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.payment.domain.PaymentPlatform;
import com.biharibazaar.api.payment.dto.PaymentResponse;
import com.biharibazaar.api.payment.dto.PaymentStatusResponse;

/**
 * Customer payments. Every method checks that the order belongs to the caller.
 */
public interface PaymentService {

    /**
     * Starts a PayPal payment and closes any earlier open one. Repeating a key returns the same payment.
     */
    PaymentResponse create(String userPublicId, String orderPublicId, String idempotencyKey, PaymentPlatform platform);

    /**
     * Captures an approved payment, verifies it and returns the resulting state. Safe to repeat.
     *
     * @param paypalOrderId null for the latest payment
     */
    PaymentStatusResponse capture(String userPublicId, String orderPublicId, String paypalOrderId);

    /**
     * Records that the customer cancelled. The order can still be paid until its deadline. Safe to repeat.
     *
     * @param paypalOrderId null for the latest payment
     */
    PaymentStatusResponse cancel(String userPublicId, String orderPublicId, String paypalOrderId);

    PaymentStatusResponse status(String userPublicId, String orderPublicId);
}
