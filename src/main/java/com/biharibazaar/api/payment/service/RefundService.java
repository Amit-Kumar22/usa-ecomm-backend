package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.payment.dto.RefundRequest;
import com.biharibazaar.api.payment.dto.RefundResponse;

public interface RefundService {

    /**
     * Refunds all or part of an order's payment. Repeating a key never refunds twice.
     */
    RefundResponse refund(String adminPublicId, String orderPublicId, String idempotencyKey, RefundRequest request);

    /**
     * Finds out what happened to a refund that is still PENDING.
     */
    void resolvePending(Long refundId);
}
