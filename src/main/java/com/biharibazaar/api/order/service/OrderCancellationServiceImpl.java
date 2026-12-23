package com.biharibazaar.api.order.service;

import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.outbox.OutboxPublisher;
import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderActor;
import com.biharibazaar.api.order.domain.OrderStateMachine;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.order.event.OrderCancelledEvent;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.pricing.service.CouponService;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Cancelling, returning the stock and coupon, and saving the refund are one transaction. PayPal is called
 * after it, so a PayPal outage cannot lose the refund or bring the order back.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderCancellationServiceImpl implements OrderCancellationService {

    private static final Set<OrderStatus> BY_CUSTOMER =
            EnumSet.of(OrderStatus.PENDING_PAYMENT, OrderStatus.PAID, OrderStatus.PROCESSING);
    private static final Set<OrderStatus> BY_STAFF = EnumSet.of(OrderStatus.PENDING_PAYMENT, OrderStatus.PAID,
            OrderStatus.PROCESSING, OrderStatus.PACKED, OrderStatus.ON_HOLD);

    private final LockRetryTemplate transactions;
    private final CustomerOrderRepository orderRepository;
    private final UserLookup userLookup;
    private final OrderPayments payments;
    private final InventoryReservationService reservations;
    private final CouponService couponService;
    private final CheckoutRewards checkoutRewards;
    private final OrderStateMachine stateMachine;
    private final OutboxPublisher outbox;

    /**
     * Whether the customer can cancel. A payment being confirmed has to finish first.
     */
    static boolean isCancellableByCustomer(CustomerOrder order) {
        return BY_CUSTOMER.contains(order.getStatus()) && !order.isCaptureInProgress();
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public void cancelByCustomer(String userPublicId, String orderPublicId, String reason) {
        cancel(() -> orderRepository.findByPublicIdAndUserId(orderPublicId,
                        userLookup.requireActiveCaller(userPublicId).getId()).map(CustomerOrder::getId),
                orderPublicId, BY_CUSTOMER, OrderActor.customer(userPublicId), reason);
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    public void cancelByStaff(String staffId, String orderPublicId, String reason) {
        cancel(() -> orderRepository.findIdByPublicId(orderPublicId), orderPublicId, BY_STAFF,
                OrderActor.staff(staffId), reason);
    }

    private void cancel(Supplier<Optional<Long>> find, String orderPublicId, Set<OrderStatus> from, OrderActor actor,
                        String reason) {
        // Found in a separate transaction, so that the order is first loaded under its lock.
        Long orderId = transactions.execute(find).orElseThrow(() -> NotFoundException.of("Order", orderPublicId));
        payments.sendRefunds(transactions.execute(() -> cancel(orderId, from, actor, reason.strip())));
    }

    private List<Long> cancel(Long orderId, Set<OrderStatus> from, OrderActor actor, String reason) {
        CustomerOrder order = orderRepository.findByIdForUpdate(orderId).orElseThrow();
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return List.of();
        }
        if (!from.contains(order.getStatus())) {
            throw new ConflictException(ErrorCode.ORDER_NOT_CANCELLABLE,
                    "The order can no longer be cancelled: it is " + order.getStatus() + ".");
        }
        payments.closeOpen(order);
        order.recordCancelReason(reason);
        stateMachine.transition(order, OrderStatus.CANCELLED, actor, reason);
        reservations.release(order.getOrderNumber(), "Order cancelled");
        couponService.release(order.getId());
        checkoutRewards.release(order.getId());
        List<Long> refunds = payments.requestFullRefund(order, "cancel", "Order cancelled", actor.id());
        outbox.publish(order.getPublicId(),
                new OrderCancelledEvent(order.getPublicId(), order.getOrderNumber(), !refunds.isEmpty()));
        log.info("Order {} cancelled by {}", order.getOrderNumber(), actor.type());
        return refunds;
    }
}
