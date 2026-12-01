package com.biharibazaar.api.order.service;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.order.domain.CustomerOrder;

import java.util.List;

/**
 * What orders need from payments. Implemented by the payment module. Except for {@link #sendRefunds},
 * callers hold the order's lock in their own transaction.
 */
public interface OrderPayments {

    /**
     * Closes payments that have not taken money, so that they can no longer be captured.
     *
     * @throws com.biharibazaar.api.common.error.ConflictException PAYMENT_IN_PROGRESS during a capture
     */
    void closeOpen(CustomerOrder order);

    /**
     * Saves refunds of everything that is left, also of duplicate payments.
     *
     * @param key         names the cause; repeating it adds no refunds
     * @param reason      shown to the customer by PayPal
     * @param requestedBy user publicId
     * @return the refunds to send; empty when nothing is left
     */
    List<Long> requestFullRefund(CustomerOrder order, String key, String reason, String requestedBy);

    /**
     * Saves a refund of part of the payment that settled the order.
     *
     * @throws com.biharibazaar.api.common.error.BusinessRuleException REFUND_LIMIT_EXCEEDED
     */
    Long requestRefund(CustomerOrder order, Money amount, String key, String reason, String requestedBy);

    /**
     * Sends saved refunds to PayPal. Call it after the transaction. It never fails: reconciliation retries
     * refunds without an answer, and admins are told about refused ones.
     */
    void sendRefunds(List<Long> refundIds);
}
