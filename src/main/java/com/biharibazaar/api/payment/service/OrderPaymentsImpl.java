package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.service.OrderPayments;
import com.biharibazaar.api.payment.domain.Payment;
import com.biharibazaar.api.payment.domain.Refund;
import com.biharibazaar.api.payment.repository.PaymentRepository;
import com.biharibazaar.api.payment.repository.RefundRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderPaymentsImpl implements OrderPayments {

    private final PaymentTransitions transitions;
    private final RefundService refundService;
    private final RefundLimits refundLimits;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void closeOpen(CustomerOrder order) {
        transitions.supersedeOpen(order);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Long> requestFullRefund(CustomerOrder order, String key, String reason, String requestedBy) {
        List<Long> refunds = new ArrayList<>();
        for (Payment payment : refundable(order)) {
            Money left = refundLimits.left(payment);
            if (left.isPositive()) {
                refunds.add(save(payment, left, key + ":" + payment.getPublicId(), reason, requestedBy));
            }
        }
        return refunds;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Long requestRefund(CustomerOrder order, Money amount, String key, String reason, String requestedBy) {
        Payment payment = refundable(order).stream().filter(Payment::isSettlesOrder).findFirst()
                .orElseThrow(() -> new ConflictException(ErrorCode.ORDER_NOT_REFUNDABLE, "There is no payment to refund."));
        Money left = refundLimits.left(payment);
        if (amount.isGreaterThan(left)) {
            throw new BusinessRuleException(ErrorCode.REFUND_LIMIT_EXCEEDED, "At most " + left + " can still be refunded.");
        }
        return save(payment, amount, key, reason, requestedBy);
    }

    @Override
    public void sendRefunds(List<Long> refundIds) {
        for (Long refundId : refundIds) {
            try {
                refundService.resolvePending(refundId);
            } catch (RuntimeException ex) {
                log.warn("Refund {} could not be sent; reconciliation will try again", refundId, ex);
            }
        }
    }

    private List<Payment> refundable(CustomerOrder order) {
        return paymentRepository.findByOrderIdOrderByIdAsc(order.getId()).stream()
                .filter(payment -> payment.isCaptured() && payment.getReversedAt() == null).toList();
    }

    private Long save(Payment payment, Money amount, String key, String reason, String requestedBy) {
        return refundRepository.saveAndFlush(new Refund(payment, amount, reason, requestedBy,
                Refund.AUTOMATIC_KEY_PREFIX + key, null)).getId();
    }
}
