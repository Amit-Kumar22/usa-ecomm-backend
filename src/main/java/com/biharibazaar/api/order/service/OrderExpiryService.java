package com.biharibazaar.api.order.service;

import com.biharibazaar.api.cart.domain.Cart;
import com.biharibazaar.api.cart.service.CartLine;
import com.biharibazaar.api.cart.service.CartStore;
import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderActor;
import com.biharibazaar.api.order.domain.OrderItem;
import com.biharibazaar.api.order.domain.OrderStateMachine;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.pricing.service.CouponService;
import com.biharibazaar.api.user.domain.UserStatus;
import com.biharibazaar.api.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Expires unpaid orders: releases their stock and coupon use, and puts the items back in the cart.
 */
@Slf4j
@Service
public class OrderExpiryService {

    private static final int BATCH_SIZE = 200;

    private final CustomerOrderRepository orderRepository;
    private final InventoryReservationService reservationService;
    private final CouponService couponService;
    private final CheckoutRewards checkoutRewards;
    private final CartStore cartStore;
    private final UserRepository userRepository;
    private final OrderStateMachine stateMachine;
    private final TransactionTemplate transactions;

    public OrderExpiryService(CustomerOrderRepository orderRepository, InventoryReservationService reservationService,
                              CouponService couponService, CartStore cartStore, UserRepository userRepository,
                              OrderStateMachine stateMachine,
                              PlatformTransactionManager transactionManager, CheckoutRewards checkoutRewards) {
        this.checkoutRewards = checkoutRewards;
        this.orderRepository = orderRepository;
        this.reservationService = reservationService;
        this.couponService = couponService;
        this.cartStore = cartStore;
        this.userRepository = userRepository;
        this.stateMachine = stateMachine;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    /**
     * Each order has its own transaction. One that fails (for example because the stock job is releasing
     * the same hold) is tried again on the next run.
     *
     * @return number of orders expired
     */
    public int expireDue(Instant now) {
        int expired = 0;
        for (CustomerOrderRepository.DueOrder due : orderRepository.findDue(now, PageRequest.of(0, BATCH_SIZE))) {
            try {
                if (Boolean.TRUE.equals(transactions.execute(status -> expire(due, now)))) {
                    expired++;
                }
            } catch (RuntimeException ex) {
                log.warn("Could not expire order {}; it will be tried again", due.getId(), ex);
            }
        }
        if (expired > 0) {
            log.info("Expired {} unpaid order(s)", expired);
        }
        return expired;
    }

    private boolean expire(CustomerOrderRepository.DueOrder due, Instant now) {
        // Cart before stock, the same lock order as placing an order.
        Optional<Cart> cart = userRepository.findById(due.getUserId())
                .filter(user -> user.getStatus() != UserStatus.DELETED)
                .map(cartStore::lockForUser);
        CustomerOrder order = orderRepository.findByIdForUpdate(due.getId()).orElseThrow();
        if (!order.isExpirable(now)) {
            return false;
        }
        stateMachine.transition(order, OrderStatus.EXPIRED, OrderActor.SYSTEM, "Not paid in time");
        reservationService.release(order.getOrderNumber(), "Order expired unpaid");
        couponService.release(order.getId());
        checkoutRewards.release(order.getId());
        cart.ifPresent(locked -> cartStore.addAll(locked, order.getItems().stream()
                .map(item -> new CartLine(item.getVariantId(), item.getQuantity())).toList(),
                order.getItems().stream().collect(Collectors.toMap(OrderItem::getVariantId,
                        item -> order.money(item.getUnitPriceMinor())))));
        return true;
    }
}
