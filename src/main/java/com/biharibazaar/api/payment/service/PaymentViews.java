package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.payment.domain.Payment;
import com.biharibazaar.api.payment.domain.Refund;
import com.biharibazaar.api.payment.dto.AdminPaymentResponse;
import com.biharibazaar.api.payment.dto.RefundResponse;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class PaymentViews {

    public RefundResponse refund(Refund refund) {
        return new RefundResponse(refund.getPublicId(), refund.getPayment().getPublicId(), refund.getPaypalRefundId(),
                MoneyResponse.of(refund.amount()), refund.getReason(), refund.getStatus(), refund.getFailureReason(),
                refund.getRequestedBy(), refund.getCreatedAt());
    }

    public AdminPaymentResponse payment(Payment p, CustomerOrder order, List<Refund> refunds) {
        return new AdminPaymentResponse(p.getPublicId(), order.getPublicId(), order.getOrderNumber(), order.getStatus(),
                order.getPaymentStatus(),
                order.getReviewReason(), p.getStatus(), p.getPlatform(), p.getPaypalOrderId(), p.getPaypalCaptureId(),
                p.getPayerId(), p.getPayerEmail(), MoneyResponse.of(p.amount()),
                p.isCaptured() ? MoneyResponse.of(p.capturedAmount()) : null,
                p.isCaptured() ? MoneyResponse.of(Money.ofMinor(p.getRefundedAmountMinor(), p.getCapturedCurrency())) : null,
                p.isSettlesOrder(), p.getFailureReason(), p.getCapturedAt(), p.getReversedAt(),
                refunds.stream().map(this::refund).toList(), p.getCreatedAt(), p.getUpdatedAt());
    }
}
