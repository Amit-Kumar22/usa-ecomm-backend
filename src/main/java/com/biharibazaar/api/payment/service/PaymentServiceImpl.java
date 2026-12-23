package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.ShippingAddress;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.payment.config.PaymentProperties;
import com.biharibazaar.api.payment.domain.Payment;
import com.biharibazaar.api.payment.domain.PaymentPlatform;
import com.biharibazaar.api.payment.domain.PaymentStatus;
import com.biharibazaar.api.payment.dto.PaymentResponse;
import com.biharibazaar.api.payment.dto.PaymentStatusResponse;
import com.biharibazaar.api.payment.gateway.GatewayOrder;
import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.biharibazaar.api.payment.gateway.PaymentGatewayException;
import com.biharibazaar.api.payment.repository.PaymentRepository;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Calls PayPal only between transactions, never inside one.
 */
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final LockRetryTemplate transactions;
    private final PaymentTransitions transitions;
    private final PaymentCaptureService captureService;
    private final PaymentGateway gateway;
    private final PaymentRepository paymentRepository;
    private final CustomerOrderRepository orderRepository;
    private final UserLookup userLookup;
    private final PaymentProperties properties;
    private final Clock clock;

    @Override
    public PaymentResponse create(String userPublicId, String orderPublicId, String idempotencyKey,
                                  PaymentPlatform platform) {
        PaymentProperties.ReturnUrls urls = properties.paypal().urls(platform);
        if (!urls.isComplete()) {
            throw notConfigured();
        }
        try {
            gateway.requireConfigured();
        } catch (PaymentGatewayException ex) {
            throw notConfigured();
        }
        Prepared prepared = transactions.execute(() ->
                prepare(userPublicId, orderPublicId, idempotencyKey, platform, urls));
        if (prepared.order() == null) {
            return response(prepared.payment());
        }
        Payment payment = prepared.payment();
        try {
            // Repeating the request with the same id returns the same PayPal order.
            return response(transitions.created(payment.getId(),
                    gateway.createPayment(prepared.order(), payment.getPublicId())));
        } catch (PaymentGatewayException ex) {
            if (ex.getKind() == PaymentGatewayException.Kind.UNAVAILABLE) {
                throw new BusinessRuleException(ErrorCode.PAYMENT_GATEWAY_UNAVAILABLE,
                        "PayPal is not answering right now. Try again with the same Idempotency-Key.");
            }
            transitions.creationFailed(payment.getId(), ex.getIssue());
            throw creationRejected();
        }
    }

    /**
     * Finds or creates the payment.
     *
     * @return with a gateway order only when PayPal still has to be called
     */
    private Prepared prepare(String userPublicId, String orderPublicId, String idempotencyKey,
                             PaymentPlatform platform, PaymentProperties.ReturnUrls urls) {
        User user = userLookup.requireActiveCaller(userPublicId);
        CustomerOrder order = orderRepository.findIdByPublicId(orderPublicId)
                .flatMap(orderRepository::findByIdForUpdate)
                .filter(found -> found.getUserId().equals(user.getId()))
                .orElseThrow(() -> NotFoundException.of("Order", orderPublicId));
        Payment payment = paymentRepository.findByOrderIdAndIdempotencyKey(order.getId(), idempotencyKey).orElse(null);
        if (payment != null) {
            if (payment.getPlatform() != platform) {
                throw new BusinessRuleException(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                        "This Idempotency-Key was already used for a different request.");
            }
            if (payment.getPaypalOrderId() != null || payment.getStatus() == PaymentStatus.CANCELLED) {
                return new Prepared(payment, null);
            }
            if (payment.getStatus() == PaymentStatus.FAILED) {
                throw creationRejected();
            }
        }
        if (!order.isPayable(Instant.now(clock))) {
            throw notPayable();
        }
        if (payment == null) {
            transitions.supersedeOpen(order);
            payment = paymentRepository.saveAndFlush(new Payment(order.getId(), platform, idempotencyKey, order.total()));
        }
        return new Prepared(payment, gatewayOrder(order, urls));
    }

    @Override
    public PaymentStatusResponse capture(String userPublicId, String orderPublicId, String paypalOrderId) {
        Long paymentId = requirePayment(userPublicId, orderPublicId, paypalOrderId);
        PaymentCaptureService.CaptureOutcome outcome;
        try {
            outcome = captureService.capture(paymentId);
        } catch (PaymentGatewayException ex) {
            throw notConfigured();
        }
        switch (outcome) {
            case NOT_APPROVED -> throw new ConflictException(ErrorCode.PAYMENT_NOT_APPROVED,
                    "The payment has not been approved in PayPal yet.");
            case DECLINED -> throw new BusinessRuleException(ErrorCode.PAYMENT_DECLINED,
                    "PayPal could not complete this payment. Start a new one and choose another way to pay.");
            default -> {
                PaymentStatusResponse state = read(userPublicId, orderPublicId, paymentId);
                boolean refused = outcome == PaymentCaptureService.CaptureOutcome.SKIPPED && !state.payable()
                        && !state.confirming() && state.payment().status().isOpen();
                if (refused) {
                    throw notPayable();
                }
                return state;
            }
        }
    }

    @Override
    public PaymentStatusResponse cancel(String userPublicId, String orderPublicId, String paypalOrderId) {
        Long paymentId = requirePayment(userPublicId, orderPublicId, paypalOrderId);
        transitions.cancelByCustomer(paymentId);
        return read(userPublicId, orderPublicId, paymentId);
    }

    @Override
    public PaymentStatusResponse status(String userPublicId, String orderPublicId) {
        return read(userPublicId, orderPublicId, null);
    }

    private Long requirePayment(String userPublicId, String orderPublicId, String paypalOrderId) {
        return transactions.execute(() -> {
            CustomerOrder order = requireOrder(userPublicId, orderPublicId);
            return (paypalOrderId == null || paypalOrderId.isBlank()
                    ? paymentRepository.findFirstByOrderIdOrderByIdDesc(order.getId())
                    : paymentRepository.findByOrderIdAndPaypalOrderId(order.getId(), paypalOrderId.strip()))
                    .map(Payment::getId)
                    .orElseThrow(() -> new NotFoundException("This order has no such payment."));
        });
    }

    /**
     * @param paymentId null for the payment that settled the order, otherwise the latest
     */
    private PaymentStatusResponse read(String userPublicId, String orderPublicId, Long paymentId) {
        return transactions.execute(() -> {
            CustomerOrder order = requireOrder(userPublicId, orderPublicId);
            Optional<Payment> payment = paymentId != null ? paymentRepository.findById(paymentId)
                    : paymentRepository.findFirstByOrderIdAndSettlesOrderTrue(order.getId())
                    .or(() -> paymentRepository.findFirstByOrderIdOrderByIdDesc(order.getId()));
            return new PaymentStatusResponse(order.getPublicId(), order.getOrderNumber(), order.getStatus(),
                    order.getPaymentStatus(),
                    MoneyResponse.of(order.total()), order.isPayable(Instant.now(clock)) && !order.isCaptureInProgress(),
                    order.getPaymentExpiresAt(), order.isCaptureInProgress(),
                    payment.map(p -> new PaymentStatusResponse.PaymentAttempt(p.getPaypalOrderId(), p.getStatus(),
                            p.getFailureReason())).orElse(null));
        });
    }

    private CustomerOrder requireOrder(String userPublicId, String orderPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        return orderRepository.findByPublicIdAndUserId(orderPublicId, user.getId())
                .orElseThrow(() -> NotFoundException.of("Order", orderPublicId));
    }

    private static GatewayOrder gatewayOrder(CustomerOrder order, PaymentProperties.ReturnUrls urls) {
        List<GatewayOrder.Item> items = order.getItems().stream()
                .map(item -> new GatewayOrder.Item(item.getProductName() + " (" + item.getVariantName() + ")", item.getSku(),
                        item.getQuantity(), order.money(item.getUnitPriceMinor()), order.money(item.getNetAmountMinor())))
                .toList();
        ShippingAddress to = order.getShippingAddress();
        return new GatewayOrder(order.getPublicId(), order.getOrderNumber(), items,
                order.money(order.getItemsSubtotalMinor() - order.getItemDiscountMinor()),
                order.money(order.getComboDiscountMinor() + order.getCouponDiscountMinor()
                        + order.getPointsDiscountMinor() + order.getStoreCreditMinor()),
                order.money(order.getShippingFeeMinor()),
                order.money(order.getPackagingFeeMinor()),
                order.money(order.getImportDutiesMinor() + order.getCustomsFeesMinor() + order.getSalesTaxMinor()),
                order.total(),
                new GatewayOrder.Address(to.getFullName(), to.getLine1(), to.getLine2(), to.getCity(), to.getStateCode(),
                        to.getZip(), to.getCountryCode()),
                urls.returnUrl(), urls.cancelUrl());
    }

    private static PaymentResponse response(Payment payment) {
        return new PaymentResponse(payment.getPaypalOrderId(), payment.getApproveUrl(), payment.getStatus());
    }

    private static ConflictException notPayable() {
        return new ConflictException(ErrorCode.ORDER_NOT_PAYABLE, "This order can no longer be paid.");
    }

    private static BusinessRuleException creationRejected() {
        return new BusinessRuleException(ErrorCode.PAYMENT_REJECTED,
                "PayPal could not start this payment. Try again with a new Idempotency-Key.");
    }

    private static BusinessRuleException notConfigured() {
        return new BusinessRuleException(ErrorCode.PAYMENTS_NOT_CONFIGURED, "PayPal payments are not available right now.");
    }

    private record Prepared(Payment payment, GatewayOrder order) {
    }
}
