package com.biharibazaar.api.order;

import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderActor;
import com.biharibazaar.api.order.domain.OrderPaymentStatus;
import com.biharibazaar.api.order.domain.OrderStateMachine;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.order.domain.OrderStatusChange;
import com.biharibazaar.api.order.domain.OrderStatusChanged;
import com.biharibazaar.api.order.repository.OrderStatusChangeRepository;
import com.biharibazaar.api.shipping.domain.ShipmentStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.BeanUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class OrderStateMachineTest {

    /** Written out again on purpose, so that a change to the real table must be made twice. */
    private static final Map<String, String> EXPECTED = Map.ofEntries(
            Map.entry("PENDING_PAYMENT", "PAYMENT_PENDING_REVIEW PAID ON_HOLD CANCELLED EXPIRED"),
            Map.entry("PAYMENT_PENDING_REVIEW", "PENDING_PAYMENT PAID ON_HOLD"),
            Map.entry("PAID", "PROCESSING ON_HOLD CANCELLED REFUNDED"),
            Map.entry("PROCESSING", "PACKED ON_HOLD CANCELLED REFUNDED"),
            Map.entry("PACKED", "SHIPPED ON_HOLD CANCELLED REFUNDED"),
            Map.entry("SHIPPED", "IN_TRANSIT CUSTOMS_CLEARANCE OUT_FOR_DELIVERY DELIVERED DELIVERY_FAILED "
                    + "RETURNED_TO_ORIGIN REFUNDED"),
            Map.entry("IN_TRANSIT", "CUSTOMS_CLEARANCE OUT_FOR_DELIVERY DELIVERED DELIVERY_FAILED RETURNED_TO_ORIGIN REFUNDED"),
            Map.entry("CUSTOMS_CLEARANCE", "IN_TRANSIT OUT_FOR_DELIVERY DELIVERED DELIVERY_FAILED RETURNED_TO_ORIGIN REFUNDED"),
            Map.entry("OUT_FOR_DELIVERY", "DELIVERED DELIVERY_FAILED RETURNED_TO_ORIGIN REFUNDED"),
            Map.entry("DELIVERY_FAILED", "IN_TRANSIT OUT_FOR_DELIVERY DELIVERED RETURNED_TO_ORIGIN REFUNDED"),
            Map.entry("DELIVERED", "REFUNDED"),
            Map.entry("RETURNED_TO_ORIGIN", "REFUNDED"),
            Map.entry("ON_HOLD", "CANCELLED REFUNDED"),
            Map.entry("EXPIRED", "ON_HOLD"),
            Map.entry("CANCELLED", "ON_HOLD"),
            Map.entry("REFUNDED", ""));

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final OrderActor STAFF = OrderActor.staff("staff-1");

    private final OrderStatusChangeRepository history = mock(OrderStatusChangeRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final OrderStateMachine machine =
            new OrderStateMachine(history, events, Clock.fixed(NOW, ZoneOffset.UTC));

    static Stream<Arguments> everyPair() {
        return Arrays.stream(OrderStatus.values())
                .flatMap(from -> Arrays.stream(OrderStatus.values()).map(to -> Arguments.of(from, to)));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("everyPair")
    void onlyListedChangesAreMadeAndEachIsRecorded(OrderStatus from, OrderStatus to) {
        CustomerOrder order = order(from, OrderPaymentStatus.UNPAID);
        if (!Set.of(EXPECTED.get(from.name()).split(" ")).contains(to.name())) {
            assertRefused(() -> machine.transition(order, to, STAFF, "note"));
            assertThat(order.getStatus()).isEqualTo(from);
            return;
        }
        machine.transition(order, to, STAFF, "note");
        assertThat(order.getStatus()).isEqualTo(to);
        OrderStatusChange change = recorded();
        assertThat(change.getFromStatus()).isEqualTo(from);
        assertThat(change.getToStatus()).isEqualTo(to);
        assertThat(change.getActorType()).isEqualTo(OrderActor.Type.STAFF);
        assertThat(change.getActorId()).isEqualTo("staff-1");
        assertThat(change.getNote()).isEqualTo("note");
        assertThat(change.isOverride()).isFalse();
        assertThat(change.getOccurredAt()).isEqualTo(NOW);
        verify(events).publishEvent(new OrderStatusChanged(order, from, to));
    }

    @Test
    void theExpectedTableCoversEveryStatus() {
        assertThat(EXPECTED.keySet()).isEqualTo(
                Arrays.stream(OrderStatus.values()).map(Enum::name).collect(Collectors.toSet()));
    }

    @Test
    void aRefundedCancelledOrderStaysCancelled() {
        CustomerOrder order = order(OrderStatus.CANCELLED, OrderPaymentStatus.REFUNDED);
        assertRefused(() -> machine.transition(order, OrderStatus.ON_HOLD, STAFF, null));
    }

    @Test
    void anOrderContinuesWhereItWasHeld() {
        for (OrderStatus status : Set.of(OrderStatus.PAID, OrderStatus.PROCESSING, OrderStatus.PACKED)) {
            CustomerOrder order = order(status, OrderPaymentStatus.PAID);
            machine.transition(order, OrderStatus.ON_HOLD, STAFF, "check");
            assertThat(order.getHeldFrom()).isEqualTo(status);
            machine.resume(order, STAFF, "fine");
            assertThat(order.getStatus()).isEqualTo(status);
            assertThat(order.getHeldFrom()).isNull();
        }
    }

    @Test
    void aHoldFromAPaymentProblemCannotBeResumed() {
        CustomerOrder order = order(OrderStatus.PENDING_PAYMENT, OrderPaymentStatus.PAID);
        machine.transition(order, OrderStatus.ON_HOLD, OrderActor.PAYMENT, "wrong amount");
        assertRefused(() -> machine.resume(order, STAFF, "go"));
        assertRefused(() -> machine.resume(order(OrderStatus.PAID, OrderPaymentStatus.PAID), STAFF, "go"));
    }

    @ParameterizedTest(name = "override {0} -> {1}")
    @MethodSource("everyPair")
    void anOverrideNeverCrossesTheHandover(OrderStatus from, OrderStatus to) {
        Set<OrderStatus> before = EnumSet.of(OrderStatus.PAID, OrderStatus.PROCESSING, OrderStatus.PACKED, OrderStatus.ON_HOLD);
        CustomerOrder order = order(from, OrderPaymentStatus.PAID);
        if (from.isHandedOver()) {
            ReflectionTestUtils.setField(order, "shippedAt", NOW);
        }
        boolean allowed = from != to && (before.contains(from) && before.contains(to)
                || from.isHandedOver() && to.isHandedOver());
        if (!allowed) {
            assertRefused(() -> machine.override(order, to, STAFF, "correction"));
            verifyNoInteractions(history);
            return;
        }
        machine.override(order, to, STAFF, "correction");
        assertThat(order.getStatus()).isEqualTo(to);
        assertThat(recorded().isOverride()).isTrue();
        assertRefused(() -> machine.override(order(from, OrderPaymentStatus.UNPAID), to, STAFF, "correction"));
    }

    @ParameterizedTest(name = "tracking {0} -> {1}")
    @MethodSource("everyPair")
    void parcelsFollowTheSameRulesAsOrders(OrderStatus from, OrderStatus to) {
        if (from.isHandedOver() && to.isHandedOver()) {
            assertThat(ShipmentStatus.valueOf(from.name()).canMoveTo(ShipmentStatus.valueOf(to.name())))
                    .isEqualTo(Set.of(EXPECTED.get(from.name()).split(" ")).contains(to.name()));
        }
    }

    @Test
    void trackingStatusesMapToTheOrderStatusOfTheSameName() {
        for (ShipmentStatus status : ShipmentStatus.values()) {
            OrderStatus mapped = status.orderStatus();
            assertThat(status.isHandedOver()).isEqualTo(mapped != null);
            if (mapped != null) {
                assertThat(mapped.name()).isEqualTo(status.name());
                assertThat(mapped.isHandedOver()).isTrue();
            }
        }
    }

    private OrderStatusChange recorded() {
        ArgumentCaptor<OrderStatusChange> change = ArgumentCaptor.forClass(OrderStatusChange.class);
        verify(history).save(change.capture());
        verify(events).publishEvent(any(OrderStatusChanged.class));
        return change.getValue();
    }

    private static void assertRefused(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class,
                ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INVALID_ORDER_TRANSITION));
    }

    private static CustomerOrder order(OrderStatus status, OrderPaymentStatus paymentStatus) {
        try {
            var constructor = CustomerOrder.class.getDeclaredConstructor();
            CustomerOrder order = BeanUtils.instantiateClass(constructor);
            ReflectionTestUtils.setField(order, "id", 1L);
            ReflectionTestUtils.setField(order, "status", status);
            ReflectionTestUtils.setField(order, "paymentStatus", paymentStatus);
            return order;
        } catch (NoSuchMethodException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
