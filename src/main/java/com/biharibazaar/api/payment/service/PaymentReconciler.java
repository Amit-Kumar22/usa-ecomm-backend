package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.payment.config.PaymentProperties;
import com.biharibazaar.api.payment.domain.Payment;
import com.biharibazaar.api.payment.domain.PaymentStatus;
import com.biharibazaar.api.payment.gateway.GatewayPayment;
import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.biharibazaar.api.payment.gateway.PaymentGatewayException;
import com.biharibazaar.api.payment.repository.PaymentRepository;
import com.biharibazaar.api.payment.repository.RefundRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Compares unfinished payments and refunds with PayPal, in case an answer or a webhook was lost. A
 * problem with one item does not stop the others.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentReconciler {

    private static final int BATCH_SIZE = 100;
    private static final List<PaymentStatus> UNFINISHED =
            List.of(PaymentStatus.CREATED, PaymentStatus.APPROVED, PaymentStatus.PENDING);

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final PaymentTransitions transitions;
    private final PaymentCaptureService captureService;
    private final RefundService refundService;
    private final PaymentGateway gateway;
    private final PaymentProperties properties;

    public void reconcile(Instant now) {
        try {
            gateway.requireConfigured();
        } catch (PaymentGatewayException ex) {
            return;
        }
        Instant cutoff = now.minus(properties.reconcileMinAge());
        forEach(after -> paymentRepository.findIdsToReconcile(UNFINISHED, cutoff, after, PageRequest.of(0, BATCH_SIZE)),
                "payment", this::reconcilePayment);
        forEach(after -> refundRepository.findPendingIds(cutoff, after, PageRequest.of(0, BATCH_SIZE)),
                "refund", refundService::resolvePending);
    }

    private void reconcilePayment(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId).orElseThrow();
        if (payment.getPaypalOrderId() == null) {
            transitions.closeUncaptured(paymentId, false);
            return;
        }
        GatewayPayment state;
        try {
            state = gateway.getPaymentStatus(payment.getPaypalOrderId());
        } catch (PaymentGatewayException ex) {
            if (ex.getKind() != PaymentGatewayException.Kind.NOT_FOUND) {
                throw ex;
            }
            if (payment.getStatus() == PaymentStatus.PENDING) {
                log.error("PayPal does not know order {} of pending payment {}. Check PAYPAL_MODE and the PayPal dashboard",
                        payment.getPaypalOrderId(), payment.getPublicId());
            } else {
                transitions.closeUncaptured(paymentId, true);
            }
            return;
        }
        transitions.apply(paymentId, state);
        if (state.capture() != null) {
            return;
        }
        boolean captureTried = state.state() == GatewayPayment.State.APPROVED
                && captureService.capture(paymentId) != PaymentCaptureService.CaptureOutcome.SKIPPED;
        if (!captureTried) {
            transitions.closeUncaptured(paymentId, false);
        }
    }

    private void forEach(Function<Long, List<Long>> nextIds, String what, Consumer<Long> action) {
        long after = 0;
        List<Long> ids;
        do {
            ids = nextIds.apply(after);
            for (Long id : ids) {
                after = id;
                try {
                    action.accept(id);
                } catch (RuntimeException ex) {
                    log.warn("Could not reconcile {} {}; it will be tried again: {}", what, id, ex.toString());
                }
            }
        } while (ids.size() == BATCH_SIZE);
    }
}
