package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.payment.domain.PaymentStatus;
import com.biharibazaar.api.payment.gateway.GatewayPayment;
import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.biharibazaar.api.payment.gateway.PaymentGatewayException;
import com.biharibazaar.api.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Captures one payment. Used by the capture endpoint, webhooks and reconciliation. Only one attempt per
 * order runs at a time.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentCaptureService {

    private final PaymentTransitions transitions;
    private final PaymentRepository paymentRepository;
    private final PaymentGateway gateway;

    public CaptureOutcome capture(Long paymentId) {
        gateway.requireConfigured();
        Optional<String> claim = transitions.beginCapture(paymentId);
        if (claim.isEmpty()) {
            return CaptureOutcome.SKIPPED;
        }
        String token = claim.get();
        String paypalOrderId = paymentRepository.findById(paymentId).orElseThrow().getPaypalOrderId();
        GatewayPayment result;
        try {
            result = gateway.capturePayment(paypalOrderId, token);
        } catch (PaymentGatewayException ex) {
            switch (ex.getKind()) {
                case NOT_APPROVED -> {
                    transitions.captureNotMade(paymentId, token, null);
                    return CaptureOutcome.NOT_APPROVED;
                }
                case DECLINED -> {
                    transitions.captureNotMade(paymentId, token, ex.getIssue());
                    return CaptureOutcome.DECLINED;
                }
                case REJECTED, NOT_FOUND -> {
                    result = confirmNothingWasTaken(paymentId, token, paypalOrderId, ex);
                    if (result == null) {
                        return CaptureOutcome.DECLINED;
                    }
                }
                default -> {
                    log.warn("The capture result of PayPal order {} is unknown: {}", paypalOrderId, ex.getMessage());
                    return CaptureOutcome.UNKNOWN;
                }
            }
        }
        if (result.capture() == null) {
            return CaptureOutcome.UNKNOWN;
        }
        return transitions.apply(paymentId, result) == PaymentStatus.FAILED ? CaptureOutcome.DECLINED : CaptureOutcome.DONE;
    }

    /**
     * An unusual refusal: checks with PayPal before treating it as a failure.
     *
     * @return PayPal's state when it has a capture or could not be read, or null when nothing was taken
     */
    private GatewayPayment confirmNothingWasTaken(Long paymentId, String token, String paypalOrderId,
                                                  PaymentGatewayException refusal) {
        try {
            GatewayPayment state = gateway.getPaymentStatus(paypalOrderId);
            if (state.capture() != null) {
                return state;
            }
        } catch (PaymentGatewayException ex) {
            if (ex.getKind() != PaymentGatewayException.Kind.NOT_FOUND) {
                return new GatewayPayment(paypalOrderId, GatewayPayment.State.APPROVED, null, null, null, null);
            }
        }
        transitions.captureNotMade(paymentId, token, refusal.getIssue());
        return null;
    }

    public enum CaptureOutcome {
        /** PayPal's answer was recorded: captured, or pending review. */
        DONE,
        NOT_APPROVED,
        DECLINED,
        /** Money may have been taken. Reconciliation or a webhook will settle it. */
        UNKNOWN,
        /** Not allowed now: already handled, running elsewhere, or the order cannot be paid. */
        SKIPPED
    }
}
