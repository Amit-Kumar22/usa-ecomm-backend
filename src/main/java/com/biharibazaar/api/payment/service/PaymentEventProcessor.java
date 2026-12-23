package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.config.AsyncConfig;
import com.biharibazaar.api.payment.domain.PaymentEvent;
import com.biharibazaar.api.payment.gateway.GatewayEvent;
import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.biharibazaar.api.payment.gateway.PaymentGatewayException;
import com.biharibazaar.api.payment.repository.PaymentEventRepository;
import com.biharibazaar.api.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Acts on stored webhook events. Capture events can arrive late or out of order, so they only trigger
 * reading the current state from PayPal. Processing the same event twice does no harm.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventProcessor {

    private static final int BATCH_SIZE = 50;

    private final PaymentEventRepository eventRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentTransitions transitions;
    private final PaymentCaptureService captureService;
    private final PaymentGateway gateway;
    private final LockRetryTemplate transactions;
    private final Clock clock;
    private final java.util.List<ExternalPaymentHandler> externalHandlers;

    @Async(AsyncConfig.PAYMENT_EVENT_EXECUTOR)
    public void processAsync(Long eventId) {
        process(eventId);
    }

    /**
     * Tries again the events that could not be processed.
     */
    public void processDue(Instant now) {
        eventRepository.findDueIds(now, PageRequest.of(0, BATCH_SIZE)).forEach(this::process);
    }

    void process(Long eventId) {
        PaymentEvent event = eventRepository.findById(eventId).orElseThrow();
        if (event.getProcessedAt() != null) {
            return;
        }
        try {
            handle(gateway.parseVerifiedWebhook(event.getPayload()));
        } catch (RuntimeException ex) {
            boolean expected = ex instanceof PaymentNotReadyException || ex instanceof PaymentGatewayException;
            boolean retry = Boolean.TRUE.equals(transactions.execute(() -> eventRepository.findById(eventId).orElseThrow()
                    .failed(ex.getClass().getSimpleName() + ": " + ex.getMessage(), Instant.now(clock))));
            if (!retry) {
                log.error("PayPal event {} ({}) could not be processed. Check it by hand", event.getPaypalEventId(),
                        event.getEventType(), ex);
            } else if (expected) {
                log.warn("PayPal event {} will be tried again: {}", event.getPaypalEventId(), ex.getMessage());
            } else {
                log.error("PayPal event {} failed and will be tried again", event.getPaypalEventId(), ex);
            }
            return;
        }
        transactions.execute(() -> {
            eventRepository.findById(eventId).orElseThrow().processed(Instant.now(clock));
            return null;
        });
    }

    private void handle(GatewayEvent event) {
        for (ExternalPaymentHandler external : externalHandlers) {
            if (external.owns(event)) {
                external.handle(event);
                return;
            }
        }
        switch (event.type()) {
            case ORDER_APPROVED -> {
                Long paymentId = requirePayment(event);
                transitions.approved(paymentId);
                if (captureService.capture(paymentId) == PaymentCaptureService.CaptureOutcome.UNKNOWN) {
                    throw new PaymentNotReadyException("The capture result is not known yet");
                }
            }
            case CAPTURE_CHANGED -> transitions.apply(requirePayment(event),
                    gateway.getPaymentStatus(requirePaypalOrderId(event)));
            case CAPTURE_REFUNDED -> transitions.applyReportedRefund(requirePayment(event), event.refund());
            case CAPTURE_REVERSED -> transitions.reversed(requirePayment(event));
            case OTHER -> log.debug("Nothing to do for PayPal event type {}", event.providerType());
        }
    }

    private Long requirePayment(GatewayEvent event) {
        return Optional.ofNullable(event.gatewayOrderId()).flatMap(paymentRepository::findIdByPaypalOrderId)
                .or(() -> Optional.ofNullable(event.captureId()).flatMap(paymentRepository::findIdByPaypalCaptureId))
                .orElseThrow(() -> new PaymentNotReadyException("No payment is recorded for PayPal event " + event.id()));
    }

    private String requirePaypalOrderId(GatewayEvent event) {
        return paymentRepository.findById(requirePayment(event)).orElseThrow().getPaypalOrderId();
    }
}
