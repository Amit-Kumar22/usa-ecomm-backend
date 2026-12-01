package com.biharibazaar.api.order.domain;

import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.order.repository.OrderStatusChangeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The only class that changes an order's status. Every change is checked against one table and written
 * to the order's history with who made it. Callers hold the order's row lock.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class OrderStateMachine {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = new EnumMap<>(OrderStatus.class);
    private static final Set<OrderStatus> RESUMABLE =
            EnumSet.of(OrderStatus.PAID, OrderStatus.PROCESSING, OrderStatus.PACKED);

    static {
        allow(OrderStatus.PENDING_PAYMENT, OrderStatus.PAYMENT_PENDING_REVIEW, OrderStatus.PAID, OrderStatus.ON_HOLD,
                OrderStatus.CANCELLED, OrderStatus.EXPIRED);
        allow(OrderStatus.PAYMENT_PENDING_REVIEW, OrderStatus.PENDING_PAYMENT, OrderStatus.PAID, OrderStatus.ON_HOLD);
        allow(OrderStatus.PAID, OrderStatus.PROCESSING, OrderStatus.ON_HOLD, OrderStatus.CANCELLED, OrderStatus.REFUNDED);
        allow(OrderStatus.PROCESSING, OrderStatus.PACKED, OrderStatus.ON_HOLD, OrderStatus.CANCELLED, OrderStatus.REFUNDED);
        allow(OrderStatus.PACKED, OrderStatus.SHIPPED, OrderStatus.ON_HOLD, OrderStatus.CANCELLED, OrderStatus.REFUNDED);
        allow(OrderStatus.SHIPPED, OrderStatus.IN_TRANSIT, OrderStatus.CUSTOMS_CLEARANCE, OrderStatus.OUT_FOR_DELIVERY,
                OrderStatus.DELIVERED, OrderStatus.DELIVERY_FAILED, OrderStatus.RETURNED_TO_ORIGIN, OrderStatus.REFUNDED);
        allow(OrderStatus.IN_TRANSIT, OrderStatus.CUSTOMS_CLEARANCE, OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED,
                OrderStatus.DELIVERY_FAILED, OrderStatus.RETURNED_TO_ORIGIN, OrderStatus.REFUNDED);
        allow(OrderStatus.CUSTOMS_CLEARANCE, OrderStatus.IN_TRANSIT, OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED,
                OrderStatus.DELIVERY_FAILED, OrderStatus.RETURNED_TO_ORIGIN, OrderStatus.REFUNDED);
        allow(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED, OrderStatus.DELIVERY_FAILED,
                OrderStatus.RETURNED_TO_ORIGIN, OrderStatus.REFUNDED);
        allow(OrderStatus.DELIVERY_FAILED, OrderStatus.IN_TRANSIT, OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED,
                OrderStatus.RETURNED_TO_ORIGIN, OrderStatus.REFUNDED);
        allow(OrderStatus.DELIVERED, OrderStatus.REFUNDED);
        allow(OrderStatus.RETURNED_TO_ORIGIN, OrderStatus.REFUNDED);
        // Continuing from a hold goes through resume().
        allow(OrderStatus.ON_HOLD, OrderStatus.CANCELLED, OrderStatus.REFUNDED);
        // Only for money that arrives after the order was closed unpaid.
        allow(OrderStatus.EXPIRED, OrderStatus.ON_HOLD);
        allow(OrderStatus.CANCELLED, OrderStatus.ON_HOLD);
        allow(OrderStatus.REFUNDED);
    }

    private final OrderStatusChangeRepository history;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public static Set<OrderStatus> allowedFrom(OrderStatus from) {
        return Collections.unmodifiableSet(ALLOWED.get(from));
    }

    public static boolean isAllowed(CustomerOrder order, OrderStatus to) {
        if (order.getStatus() == OrderStatus.CANCELLED && order.getPaymentStatus().isCaptured()) {
            return false;
        }
        return ALLOWED.get(order.getStatus()).contains(to);
    }

    /**
     * Writes the first history entry of a new, saved order.
     */
    public void created(CustomerOrder order, OrderActor actor) {
        history.save(new OrderStatusChange(order, null, actor, null, false, Instant.now(clock)));
    }

    /**
     * @throws ConflictException INVALID_ORDER_TRANSITION when the change is not allowed
     */
    public void transition(CustomerOrder order, OrderStatus to, OrderActor actor, String note) {
        if (!isAllowed(order, to)) {
            throw refused(order, to);
        }
        change(order, to, actor, note, false);
    }

    /**
     * Continues an order on hold from where it was.
     */
    public void resume(CustomerOrder order, OrderActor actor, String note) {
        if (order.getStatus() != OrderStatus.ON_HOLD) {
            throw new ConflictException(ErrorCode.INVALID_ORDER_TRANSITION, "The order is not on hold.");
        }
        if (order.getHeldFrom() == null) {
            throw new ConflictException(ErrorCode.INVALID_ORDER_TRANSITION, "This order was held because of a payment "
                    + "problem. Refund or cancel it, or ask a SUPER_ADMIN to override its status.");
        }
        change(order, order.getHeldFrom(), actor, note, false);
    }

    /**
     * Forces a status to correct a mistake. Moves no stock or money and sends no emails, so it only allows
     * statuses that match the stock: a parcel that has left the warehouse stays there, and one that has not
     * cannot be marked as shipped.
     */
    public void override(CustomerOrder order, OrderStatus to, OrderActor actor, String reason) {
        OrderStatus from = order.getStatus();
        boolean shipped = order.getShippedAt() != null;
        boolean fits = shipped ? to.isHandedOver() : RESUMABLE.contains(to) || to == OrderStatus.ON_HOLD;
        boolean open = from == OrderStatus.ON_HOLD || RESUMABLE.contains(from) || from.isHandedOver();
        if (from == to || !fits || !open || !order.getPaymentStatus().isCaptured()) {
            throw refused(order, to);
        }
        change(order, to, actor, reason, true);
    }

    private void change(CustomerOrder order, OrderStatus to, OrderActor actor, String note, boolean override) {
        OrderStatus from = order.getStatus();
        order.changeStatus(to, to == OrderStatus.ON_HOLD && RESUMABLE.contains(from) ? from : null, Instant.now(clock));
        history.save(new OrderStatusChange(order, from, actor, note, override, Instant.now(clock)));
        eventPublisher.publishEvent(new OrderStatusChanged(order, from, to));
    }

    private static ConflictException refused(CustomerOrder order, OrderStatus to) {
        return new ConflictException(ErrorCode.INVALID_ORDER_TRANSITION,
                "An order cannot change from " + order.getStatus() + " to " + to + ".");
    }

    private static void allow(OrderStatus from, OrderStatus... to) {
        ALLOWED.put(from, to.length == 0 ? EnumSet.noneOf(OrderStatus.class) : EnumSet.copyOf(List.of(to)));
    }
}
