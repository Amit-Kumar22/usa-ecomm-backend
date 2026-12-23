package com.biharibazaar.api.order;

import com.biharibazaar.api.cart.service.CartStore;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.idempotency.IdempotencyRecordRepository;
import com.biharibazaar.api.common.sequence.DocumentNumberService;
import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.order.config.OrderProperties;
import com.biharibazaar.api.order.domain.OrderStateMachine;
import com.biharibazaar.api.order.dto.CreateOrderRequest;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.order.service.CheckoutCalculator;
import com.biharibazaar.api.order.service.CheckoutServiceImpl;
import com.biharibazaar.api.order.service.OrderViews;
import com.biharibazaar.api.pricing.service.CouponService;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import com.biharibazaar.api.user.service.UserLookup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * A deadlock rolls back the whole transaction, so the whole order must be tried again with the same number.
 */
class PlaceOrderRetryTest {

    private static final String USER = "user-1";

    private final UserLookup userLookup = mock(UserLookup.class);
    private final IdempotencyRecordRepository keys = mock(IdempotencyRecordRepository.class);
    private final DocumentNumberService numbers = mock(DocumentNumberService.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final CheckoutServiceImpl service = new CheckoutServiceImpl(mock(CheckoutCalculator.class), mock(CartStore.class),
            userLookup, mock(InventoryReservationService.class), mock(CouponService.class),
            mock(CustomerOrderRepository.class), mock(OrderStateMachine.class), keys, numbers, mock(OrderViews.class),
            new OrderProperties(BigDecimal.ZERO, 20_000, 3, Duration.ofHours(24), Duration.ofMinutes(1), "-"),
            Clock.systemUTC(), transactionManager, com.biharibazaar.api.order.service.CheckoutRewards.none());
    private final CreateOrderRequest request =
            new CreateOrderRequest("address", ServiceLevel.STANDARD, null, new BigDecimal("10.00"));

    @BeforeEach
    void setUp() {
        when(transactionManager.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        when(keys.findByScopeAndOwnerReferenceAndIdempotencyKey(anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());
        when(numbers.next(any())).thenReturn("ORD-2026-000001");
    }

    @Test
    void startsAgainInANewTransactionAfterALockFailure() {
        when(userLookup.requireActiveCaller(USER))
                .thenThrow(new CannotAcquireLockException("deadlock"))
                .thenThrow(new BusinessRuleException("second attempt ran"));

        assertThatThrownBy(() -> service.placeOrder(USER, "key-12345", request)).hasMessage("second attempt ran");

        // One look for an earlier order, then two attempts; each failed attempt is rolled back.
        verify(transactionManager, times(3)).getTransaction(any());
        verify(transactionManager, times(2)).rollback(any());
        verify(numbers, times(1)).next(any());
    }

    @Test
    void givesUpAfterThreeAttempts() {
        when(userLookup.requireActiveCaller(USER)).thenThrow(new CannotAcquireLockException("deadlock"));

        assertThatThrownBy(() -> service.placeOrder(USER, "key-12345", request))
                .isInstanceOf(CannotAcquireLockException.class);

        verify(transactionManager, times(3)).rollback(any());
    }
}
