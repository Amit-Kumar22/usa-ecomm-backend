package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.payment.domain.Payment;
import com.biharibazaar.api.payment.domain.Refund;
import com.biharibazaar.api.payment.repository.RefundRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RefundLimits {

    private final RefundRepository refundRepository;

    /**
     * What can still be refunded. Refunds in progress already count. The caller holds the order's lock.
     */
    public Money left(Payment payment) {
        Money left = payment.capturedAmount();
        for (Refund refund : refundRepository.findByPaymentOrderByIdAsc(payment)) {
            if (refund.getStatus().countsTowardsLimit()) {
                left = left.minus(refund.amount());
            }
        }
        return left;
    }
}
