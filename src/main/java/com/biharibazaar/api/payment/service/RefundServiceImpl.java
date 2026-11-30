package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.common.crypto.Sha256;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.payment.domain.Payment;
import com.biharibazaar.api.payment.domain.Refund;
import com.biharibazaar.api.payment.domain.RefundStatus;
import com.biharibazaar.api.payment.dto.RefundRequest;
import com.biharibazaar.api.payment.dto.RefundResponse;
import com.biharibazaar.api.payment.gateway.GatewayRefund;
import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.biharibazaar.api.payment.gateway.PaymentGatewayException;
import com.biharibazaar.api.payment.repository.PaymentRepository;
import com.biharibazaar.api.payment.repository.RefundRepository;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * The refund is saved before PayPal is called, and its amount counts towards the limit from then on. If
 * the answer is lost, the same request id is sent again, so PayPal refunds at most once.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundServiceImpl implements RefundService {

    /** PayPal keeps request ids for a limited time, so after this an unanswered refund is left for a person. */
    private static final Duration SAFE_TO_REPEAT = Duration.ofDays(7);

    private final LockRetryTemplate transactions;
    private final PaymentTransitions transitions;
    private final PaymentGateway gateway;
    private final CustomerOrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final PaymentViews views;
    private final Clock clock;

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    public RefundResponse refund(String adminPublicId, String orderPublicId, String idempotencyKey, RefundRequest request) {
        try {
            gateway.requireConfigured();
        } catch (PaymentGatewayException ex) {
            throw new BusinessRuleException(ErrorCode.PAYMENTS_NOT_CONFIGURED, "PayPal is not configured.");
        }
        Long refundId = transactions.execute(() -> prepare(adminPublicId, orderPublicId, idempotencyKey, request));
        send(refundId);
        RefundResponse response = transactions.execute(() -> views.refund(refundRepository.findById(refundId).orElseThrow()));
        if (response.status() == RefundStatus.FAILED) {
            throw new BusinessRuleException(ErrorCode.REFUND_REJECTED,
                    "PayPal refused the refund (" + response.failureReason() + "). Use a new Idempotency-Key to try again.");
        }
        return response;
    }

    @Override
    public void resolvePending(Long refundId) {
        Refund refund = refundRepository.findById(refundId).orElseThrow();
        if (refund.getStatus() != RefundStatus.PENDING) {
            return;
        }
        if (refund.getPaypalRefundId() != null) {
            transitions.applyRefund(refundId, gateway.getRefundStatus(refund.getPaypalRefundId()));
        } else if (Instant.now(clock).isBefore(refund.getCreatedAt().plus(SAFE_TO_REPEAT))) {
            send(refundId);
        } else {
            log.error("Refund {} was never confirmed by PayPal. Check it in the PayPal dashboard", refund.getPublicId());
        }
    }

    private Long prepare(String adminPublicId, String orderPublicId, String idempotencyKey, RefundRequest request) {
        CustomerOrder order = orderRepository.findIdByPublicId(orderPublicId)
                .flatMap(orderRepository::findByIdForUpdate)
                .orElseThrow(() -> NotFoundException.of("Order", orderPublicId));
        String reason = request.reason().strip();
        String hash = Sha256.hex(String.join("\n",
                request.amount() == null ? "ALL" : request.amount().stripTrailingZeros().toPlainString(),
                request.paymentId() == null ? "" : request.paymentId(), reason));
        Optional<Refund> earlier = refundRepository.findByOrderIdAndIdempotencyKey(order.getId(), idempotencyKey);
        if (earlier.isPresent()) {
            if (!hash.equals(earlier.get().getRequestHash())) {
                throw new BusinessRuleException(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                        "This Idempotency-Key was already used for a different refund.");
            }
            return earlier.get().getId();
        }
        Payment payment = choosePayment(order, request.paymentId());
        Money left = left(payment);
        Money amount = request.amount() == null ? left : Money.ofMajor(request.amount(), left.currency());
        if (amount.isGreaterThan(left)) {
            throw new BusinessRuleException(ErrorCode.REFUND_LIMIT_EXCEEDED, "At most " + left + " can still be refunded.");
        }
        return refundRepository.saveAndFlush(new Refund(payment, amount, reason, adminPublicId, idempotencyKey, hash)).getId();
    }

    private Payment choosePayment(CustomerOrder order, String paymentPublicId) {
        List<Payment> captured = paymentRepository.findByOrderIdOrderByIdAsc(order.getId()).stream()
                .filter(payment -> payment.isCaptured() && payment.getReversedAt() == null)
                .toList();
        if (paymentPublicId != null) {
            captured = captured.stream().filter(payment -> payment.getPublicId().equals(paymentPublicId)).toList();
        }
        List<Payment> refundable = captured.stream().filter(payment -> left(payment).isPositive()).toList();
        if (refundable.size() > 1) {
            throw ValidationException.ofField("paymentId", "This order has more than one payment; choose one", "Required");
        }
        if (refundable.isEmpty()) {
            throw new ConflictException(captured.isEmpty() ? ErrorCode.ORDER_NOT_REFUNDABLE : ErrorCode.REFUND_LIMIT_EXCEEDED,
                    captured.isEmpty() ? "There is no payment to refund." : "Nothing is left to refund.");
        }
        return refundable.getFirst();
    }

    private Money left(Payment payment) {
        Money left = payment.capturedAmount();
        for (Refund refund : refundRepository.findByPaymentOrderByIdAsc(payment)) {
            if (refund.getStatus().countsTowardsLimit()) {
                left = left.minus(refund.amount());
            }
        }
        return left;
    }

    /**
     * Asks PayPal for the refund unless it has already answered.
     */
    private void send(Long refundId) {
        Call call = transactions.execute(() -> {
            Refund refund = refundRepository.findById(refundId).orElseThrow();
            return refund.getStatus() != RefundStatus.PENDING || refund.getPaypalRefundId() != null ? null
                    : new Call(refund.getPayment().getPaypalCaptureId(), refund.amount(), refund.getReason(), refund.getPublicId());
        });
        if (call == null) {
            return;
        }
        GatewayRefund result;
        try {
            result = gateway.refund(call.captureId(), call.amount(), call.reason(), call.refundPublicId(),
                    call.refundPublicId());
        } catch (PaymentGatewayException ex) {
            if (ex.getKind() == PaymentGatewayException.Kind.UNAVAILABLE) {
                log.warn("Refund {} is not confirmed yet: {}", call.refundPublicId(), ex.getMessage());
            } else {
                transitions.refundRejected(refundId, ex.getIssue());
            }
            return;
        }
        transitions.applyRefund(refundId, result);
    }

    private record Call(String captureId, Money amount, String reason, String refundPublicId) {
    }
}
