package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.outbox.OutboxPublisher;
import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderActor;
import com.biharibazaar.api.order.domain.OrderPaymentStatus;
import com.biharibazaar.api.order.domain.OrderReviewReason;
import com.biharibazaar.api.order.domain.OrderStateMachine;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.order.event.OrderPaidEvent;
import com.biharibazaar.api.order.event.OrderRefundedEvent;
import com.biharibazaar.api.order.event.PaymentFailedEvent;
import com.biharibazaar.api.order.event.OrderReviewRequiredEvent;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.payment.config.PaymentProperties;
import com.biharibazaar.api.payment.domain.Payment;
import com.biharibazaar.api.payment.domain.PaymentStatus;
import com.biharibazaar.api.payment.domain.Refund;
import com.biharibazaar.api.payment.domain.RefundStatus;
import com.biharibazaar.api.payment.gateway.GatewayCapture;
import com.biharibazaar.api.payment.gateway.GatewayPayment;
import com.biharibazaar.api.payment.gateway.GatewayRefund;
import com.biharibazaar.api.payment.repository.PaymentRepository;
import com.biharibazaar.api.payment.repository.RefundRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;

/**
 * The only place that changes payments, refunds and the payment state of orders. Each method is one
 * short transaction under the lock of the order, makes no network calls, and can safely be repeated. So
 * the capture endpoint, webhooks and reconciliation can report the same result in any order.
 *
 * <p><b>Stock and money:</b> before PayPal is asked to take money, {@link #beginCapture} makes the stock
 * hold permanent and marks the order with a capture token. The hold can expire again only after PayPal has
 * clearly said that no money was taken. While the result is unknown, the stock stays held.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentTransitions {

    private final LockRetryTemplate transactions;
    private final CustomerOrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final InventoryReservationService reservations;
    private final OrderStateMachine stateMachine;
    private final OutboxPublisher outbox;
    private final PaymentProperties properties;
    private final Clock clock;

    // ---------------------------------------------------------------- create

    /**
     * Saves PayPal's answer to creating the payment.
     */
    public Payment created(Long paymentId, GatewayPayment created) {
        return locked(paymentId, (order, payment) -> {
            if (payment.getPaypalOrderId() == null) {
                payment.created(created.gatewayOrderId(), created.approveUrl());
            }
            return payment;
        });
    }

    public void creationFailed(Long paymentId, String reason) {
        locked(paymentId, (order, payment) -> {
            if (payment.isOpen() && payment.getPaypalOrderId() == null) {
                payment.fail(reason);
            }
            return null;
        });
    }

    /**
     * The customer approved the payment. This alone never makes an order paid.
     */
    public void approved(Long paymentId) {
        locked(paymentId, (order, payment) -> {
            payment.approved();
            return null;
        });
    }

    // ---------------------------------------------------------------- capture

    /**
     * Claims the order for one capture attempt and makes its stock hold permanent. A claim older than the
     * lease can be taken over, since PayPal captures an order only once.
     *
     * @return the claim's token, or empty when this payment must not be captured now
     */
    public Optional<String> beginCapture(Long paymentId) {
        return locked(paymentId, (order, payment) -> {
            Instant now = Instant.now(clock);
            if (!payment.isOpen() || payment.getPaypalOrderId() == null) {
                return Optional.<String>empty();
            }
            boolean takeOver = order.isCaptureStale(now, properties.captureLease());
            if (!takeOver && (order.isCaptureInProgress() || !order.isPayable(now)
                    || !reservations.confirm(order.getOrderNumber()))) {
                return Optional.<String>empty();
            }
            String token = UUID.randomUUID().toString();
            order.beginCapture(token, now);
            return Optional.of(token);
        });
    }

    /**
     * PayPal clearly did not take the money. Ignored unless {@code token} still owns the claim.
     *
     * @param failure why the payment failed, or null when the customer can still approve it
     */
    public void captureNotMade(Long paymentId, String token, String failure) {
        locked(paymentId, (order, payment) -> {
            if (token.equals(order.getCaptureToken())) {
                releaseClaim(order);
                if (failure != null && payment.isOpen()) {
                    payment.fail(failure);
                    paymentFailed(order, payment, failure);
                }
            }
            return null;
        });
    }

    /**
     * Brings our records in line with PayPal's current state. This is the only way an order becomes paid.
     */
    public PaymentStatus apply(Long paymentId, GatewayPayment state) {
        return locked(paymentId, (order, payment) -> {
            if (!state.gatewayOrderId().equals(payment.getPaypalOrderId())) {
                throw new IllegalStateException("PayPal answered for a different order than payment " + payment.getPublicId());
            }
            payment.recordPayer(state.payerId(), state.payerEmail());
            GatewayCapture capture = state.capture();
            if (capture == null) {
                if (state.state() == GatewayPayment.State.APPROVED) {
                    payment.approved();
                } else if (state.state() == GatewayPayment.State.VOIDED && payment.isOpen()) {
                    payment.cancel("VOIDED");
                    releaseClaim(order);
                }
            } else if (!payment.isCaptured()) {
                switch (capture.state()) {
                    case COMPLETED, REFUNDED, PARTIALLY_REFUNDED -> settle(order, payment, capture);
                    case PENDING -> reviewPending(order, payment, capture);
                    case DECLINED, FAILED -> captureDeclined(order, payment, capture);
                }
            }
            return payment.getStatus();
        });
    }

    private void settle(CustomerOrder order, Payment payment, GatewayCapture capture) {
        Instant now = Instant.now(clock);
        boolean duplicate = order.getPaymentStatus().isCaptured();
        payment.captured(capture.id(), capture.amount(), !duplicate, now);
        if (duplicate) {
            order.flagForReview(OrderReviewReason.DUPLICATE_PAYMENT, now);
            reviewRequired(order, payment);
            return;
        }
        order.endCapture();
        supersedeOthers(order, payment);
        boolean stockHeld = order.isAwaitingPayment() && reservations.confirm(order.getOrderNumber());
        OrderReviewReason problem = problem(order, capture, stockHeld);
        if (problem != null) {
            order.flagForReview(problem, now);
            hold(order, problem);
            order.changePaymentStatus(OrderPaymentStatus.PAID);
            reviewRequired(order, payment);
            return;
        }
        stateMachine.transition(order, OrderStatus.PAID, OrderActor.PAYMENT, "PayPal capture " + capture.id());
        order.changePaymentStatus(OrderPaymentStatus.PAID);
        outbox.publish(order.getPublicId(), new OrderPaidEvent(order.getPublicId(), order.getOrderNumber(),
                payment.getPublicId(), order.getTotalMinor(), order.getCurrency(), now));
        log.info("Order {} is paid (PayPal capture {})", order.getOrderNumber(), capture.id());
    }

    private static OrderReviewReason problem(CustomerOrder order, GatewayCapture capture, boolean stockHeld) {
        if (!order.total().equals(capture.amount())) {
            return OrderReviewReason.AMOUNT_MISMATCH;
        }
        if (!order.getPublicId().equals(capture.reference())) {
            return OrderReviewReason.REFERENCE_MISMATCH;
        }
        if (capture.state() != GatewayCapture.State.COMPLETED) {
            return OrderReviewReason.REFUNDED_IN_PAYPAL;
        }
        if (!order.isAwaitingPayment()) {
            return OrderReviewReason.PAID_AFTER_EXPIRY;
        }
        return stockHeld ? null : OrderReviewReason.STOCK_NOT_HELD;
    }

    private void reviewPending(CustomerOrder order, Payment payment, GatewayCapture capture) {
        if (payment.getStatus() == PaymentStatus.PENDING) {
            return;
        }
        payment.pending(capture.id(), capture.reason());
        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            order.endCapture();
            reservations.confirm(order.getOrderNumber());
            stateMachine.transition(order, OrderStatus.PAYMENT_PENDING_REVIEW, OrderActor.PAYMENT, capture.reason());
            order.changePaymentStatus(OrderPaymentStatus.PENDING);
            supersedeOthers(order, payment);
        }
        log.info("PayPal capture {} of order {} is pending", capture.id(), order.getOrderNumber());
    }

    private void captureDeclined(CustomerOrder order, Payment payment, GatewayCapture capture) {
        boolean wasPending = payment.getStatus() == PaymentStatus.PENDING;
        if (!wasPending && !payment.isOpen()) {
            return;
        }
        String reason = capture.reason() == null ? capture.state().name() : capture.reason();
        payment.fail(reason);
        paymentFailed(order, payment, reason);
        if (wasPending && order.getStatus() == OrderStatus.PAYMENT_PENDING_REVIEW) {
            stateMachine.transition(order, OrderStatus.PENDING_PAYMENT, OrderActor.PAYMENT, "PayPal declined the payment");
            order.changePaymentStatus(OrderPaymentStatus.UNPAID);
        }
        releaseClaim(order);
        log.info("PayPal capture {} of order {} was declined", capture.id(), order.getOrderNumber());
    }

    private void paymentFailed(CustomerOrder order, Payment payment, String reason) {
        outbox.publish(order.getPublicId(), new PaymentFailedEvent(order.getPublicId(), order.getOrderNumber(),
                payment.getPublicId(), reason));
    }

    // ---------------------------------------------------------------- close

    /**
     * Cancels an open payment at the customer's request. Already closed payments stay as they are.
     *
     * @throws ConflictException PAYMENT_IN_PROGRESS when a capture has started
     */
    public Payment cancelByCustomer(Long paymentId) {
        return locked(paymentId, (order, payment) -> {
            if (payment.isOpen()) {
                requireNoCapture(order);
                payment.cancel("CANCELLED_BY_CUSTOMER");
            }
            return payment;
        });
    }

    /**
     * Reconciliation found that PayPal has not captured this payment. Ends a stale capture claim, and
     * cancels the payment when it can no longer be captured. Leaves a running capture alone.
     *
     * @param gone PayPal no longer knows the payment
     */
    public void closeUncaptured(Long paymentId, boolean gone) {
        locked(paymentId, (order, payment) -> {
            Instant now = Instant.now(clock);
            if (!payment.isOpen()
                    || (order.isCaptureInProgress() && !order.isCaptureStale(now, properties.captureLease()))) {
                return null;
            }
            if (order.isCaptureInProgress()) {
                releaseClaim(order);
            }
            if (gone || !order.isPayable(now)) {
                payment.cancel("EXPIRED");
                log.info("Payment {} of order {} cancelled as expired", payment.getPublicId(), order.getOrderNumber());
            }
            return null;
        });
    }

    /**
     * Closes the order's open payments because a newer attempt replaces them. The caller holds the order's
     * lock, in its own transaction.
     */
    public void supersedeOpen(CustomerOrder order) {
        requireNoCapture(order);
        supersedeOthers(order, null);
    }

    // ---------------------------------------------------------------- refunds and reversals

    /**
     * Saves PayPal's answer to a refund we requested.
     */
    public Refund applyRefund(Long refundId, GatewayRefund result) {
        Long paymentId = refundRepository.findPaymentId(refundId).orElseThrow();
        return locked(paymentId, (order, payment) -> {
            Refund refund = refundRepository.findById(refundId).orElseThrow();
            update(order, payment, refund, result);
            return refund;
        });
    }

    /**
     * PayPal refused the refund. Its amount can be refunded again.
     */
    public Refund refundRejected(Long refundId, String reason) {
        Long paymentId = refundRepository.findPaymentId(refundId).orElseThrow();
        return locked(paymentId, (order, payment) -> {
            Refund refund = refundRepository.findById(refundId).orElseThrow();
            if (refund.getStatus() == RefundStatus.PENDING && refund.getPaypalRefundId() == null) {
                refund.update(null, RefundStatus.FAILED, reason);
                refundFailed(order, payment, refund);
            }
            return refund;
        });
    }

    /**
     * A webhook reported a refund, which may be ours or made in the PayPal dashboard.
     *
     * @throws PaymentNotReadyException when it cannot be matched yet
     */
    public void applyReportedRefund(Long paymentId, GatewayRefund reported) {
        locked(paymentId, (order, payment) -> {
            if (!payment.isCaptured()) {
                throw new PaymentNotReadyException("The capture of payment " + payment.getPublicId() + " is not recorded yet");
            }
            List<Refund> refunds = refundRepository.findByPaymentOrderByIdAsc(payment);
            Refund refund = refunds.stream().filter(r -> reported.id().equals(r.getPaypalRefundId())).findFirst()
                    .or(() -> refunds.stream().filter(r -> r.getPublicId().equals(reported.reference())).findFirst())
                    .orElse(null);
            if (refund == null) {
                // It could be one of ours whose answer has not arrived. Counting it twice would be worse than waiting.
                if (refunds.stream().anyMatch(r -> r.getStatus() == RefundStatus.PENDING && r.getPaypalRefundId() == null)) {
                    throw new PaymentNotReadyException("A refund of payment " + payment.getPublicId() + " is still in progress");
                }
                refund = refundRepository.save(new Refund(payment, reported.amount(), "Refunded in PayPal",
                        Refund.REQUESTED_IN_PAYPAL, null, null));
            }
            update(order, payment, refund, reported);
            return null;
        });
    }

    /**
     * PayPal took the money back (chargeback or reversal).
     */
    public void reversed(Long paymentId) {
        locked(paymentId, (order, payment) -> {
            if (!payment.isCaptured()) {
                throw new PaymentNotReadyException("The capture of payment " + payment.getPublicId() + " is not recorded yet");
            }
            if (payment.getReversedAt() != null) {
                return null;
            }
            Instant now = Instant.now(clock);
            payment.reversed(now);
            order.flagForReview(OrderReviewReason.CHARGEBACK, now);
            if (payment.isSettlesOrder()) {
                hold(order, OrderReviewReason.CHARGEBACK);
            }
            reviewRequired(order, payment);
            return null;
        });
    }

    private void update(CustomerOrder order, Payment payment, Refund refund, GatewayRefund result) {
        if (refund.getStatus() == RefundStatus.COMPLETED) {
            return;
        }
        if (!refund.amount().equals(result.amount())) {
            throw new IllegalStateException("PayPal refund " + result.id() + " has a different amount than refund "
                    + refund.getPublicId());
        }
        refund.update(result.id(), result.status(), result.reason());
        if (result.status() == RefundStatus.FAILED || result.status() == RefundStatus.CANCELLED) {
            refundFailed(order, payment, refund);
        }
        if (result.status() != RefundStatus.COMPLETED) {
            return;
        }
        boolean full = payment.addRefund(refund.amount());
        if (payment.isSettlesOrder()) {
            order.changePaymentStatus(full ? OrderPaymentStatus.REFUNDED : OrderPaymentStatus.PARTIALLY_REFUNDED);
            if (full && OrderStateMachine.isAllowed(order, OrderStatus.REFUNDED)) {
                stateMachine.transition(order, OrderStatus.REFUNDED, OrderActor.PAYMENT, "Fully refunded");
            }
            if (full) {
                // Only stock that is still held is returned, so shipped units are not affected.
                reservations.release(order.getOrderNumber(), "Order refunded");
            }
        }
        outbox.publish(order.getPublicId(), new OrderRefundedEvent(order.getPublicId(), order.getOrderNumber(),
                refund.getPublicId(), refund.getAmountMinor(), refund.getCurrency()));
        log.info("Refund {} of order {} completed (PayPal refund {})", refund.getPublicId(), order.getOrderNumber(),
                result.id());
    }

    // ---------------------------------------------------------------- shared

    private void supersedeOthers(CustomerOrder order, Payment except) {
        paymentRepository.findByOrderIdAndStatusIn(order.getId(), List.of(PaymentStatus.CREATED, PaymentStatus.APPROVED))
                .stream().filter(other -> !other.equals(except))
                .forEach(other -> other.cancel(Payment.SUPERSEDED));
    }

    /**
     * No money was taken: ends the claim and lets the stock hold expire at the original deadline again.
     */
    private void releaseClaim(CustomerOrder order) {
        order.endCapture();
        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            reservations.resumeExpiry(order.getOrderNumber(), order.getPaymentExpiresAt());
        }
    }

    /**
     * Stops fulfilment when the parcel is still in the warehouse. A parcel on its way keeps its status.
     */
    private void hold(CustomerOrder order, OrderReviewReason reason) {
        if (OrderStateMachine.isAllowed(order, OrderStatus.ON_HOLD)) {
            stateMachine.transition(order, OrderStatus.ON_HOLD, OrderActor.PAYMENT, reason.description());
        }
    }

    /**
     * Nobody is waiting for the result of an automatic refund, and a cancelled order must be refunded in
     * full. So in both cases an admin has to be told.
     */
    private void refundFailed(CustomerOrder order, Payment payment, Refund refund) {
        if (refund.isAutomatic() || order.getStatus() == OrderStatus.CANCELLED) {
            order.flagForReview(OrderReviewReason.REFUND_FAILED, Instant.now(clock));
            reviewRequired(order, payment);
        }
    }

    private void reviewRequired(CustomerOrder order, Payment payment) {
        log.error("Order {} needs review: {} (payment {})", order.getOrderNumber(), order.getReviewReason(),
                payment.getPublicId());
        outbox.publish(order.getPublicId(), new OrderReviewRequiredEvent(order.getPublicId(), order.getOrderNumber(),
                order.getReviewReason(), payment.getPublicId()));
    }

    private static void requireNoCapture(CustomerOrder order) {
        if (order.isCaptureInProgress()) {
            throw new ConflictException(ErrorCode.PAYMENT_IN_PROGRESS,
                    "A payment for this order is being confirmed. Check its status in a moment.");
        }
    }

    private <T> T locked(Long paymentId, BiFunction<CustomerOrder, Payment, T> work) {
        return transactions.execute(() -> {
            Long orderId = paymentRepository.findOrderId(paymentId).orElseThrow();
            CustomerOrder order = orderRepository.findByIdForUpdate(orderId).orElseThrow();
            return work.apply(order, paymentRepository.findById(paymentId).orElseThrow());
        });
    }
}
