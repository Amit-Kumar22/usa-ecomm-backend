package com.biharibazaar.api.order.service;

import com.biharibazaar.api.cart.domain.Cart;
import com.biharibazaar.api.cart.service.CartStore;
import com.biharibazaar.api.common.crypto.Sha256;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.idempotency.IdempotencyRecord;
import com.biharibazaar.api.common.idempotency.IdempotencyRecordRepository;
import com.biharibazaar.api.common.sequence.DocumentNumberService;
import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.inventory.service.ReservationLine;
import com.biharibazaar.api.inventory.service.ReservationResult;
import com.biharibazaar.api.order.config.OrderProperties;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderActor;
import com.biharibazaar.api.order.domain.OrderStateMachine;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.order.domain.ShippingAddress;
import com.biharibazaar.api.order.dto.CheckoutPreviewRequest;
import com.biharibazaar.api.order.dto.CheckoutPreviewResponse;
import com.biharibazaar.api.order.dto.CreateOrderRequest;
import com.biharibazaar.api.order.dto.OrderResponse;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.pricing.service.CouponService;
import com.biharibazaar.api.pricing.service.CouponServiceImpl;
import com.biharibazaar.api.pricing.service.PriceBreakdown;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import com.biharibazaar.api.common.money.Money;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Placing an order is one READ COMMITTED transaction: idempotency key, stock hold, order, coupon use and
 * the emptied cart are saved together or not at all. The unique index on the key makes a concurrent
 * duplicate wait for the first request and then return its order. Locks are always taken in the order
 * key, cart, coupon, stock. After a deadlock or lock timeout the whole transaction is tried again.
 */
@Slf4j
@Service
public class CheckoutServiceImpl implements CheckoutService {

    private static final String IDEMPOTENCY_SCOPE = "ORDER_CREATE";
    private static final int MAX_ATTEMPTS = 3;

    private final CheckoutCalculator calculator;
    private final CartStore cartStore;
    private final UserLookup userLookup;
    private final InventoryReservationService reservationService;
    private final CouponService couponService;
    private final CheckoutRewards checkoutRewards;
    private final CustomerOrderRepository orderRepository;
    private final OrderStateMachine stateMachine;
    private final IdempotencyRecordRepository idempotencyRepository;
    private final DocumentNumberService documentNumbers;
    private final OrderViews views;
    private final OrderProperties properties;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public CheckoutServiceImpl(CheckoutCalculator calculator, CartStore cartStore, UserLookup userLookup,
                               InventoryReservationService reservationService, CouponService couponService,
                               CustomerOrderRepository orderRepository, OrderStateMachine stateMachine,
                               IdempotencyRecordRepository idempotencyRepository,
                               DocumentNumberService documentNumbers, OrderViews views, OrderProperties properties,
                               Clock clock, PlatformTransactionManager transactionManager,
                               CheckoutRewards checkoutRewards) {
        this.checkoutRewards = checkoutRewards;
        this.calculator = calculator;
        this.cartStore = cartStore;
        this.userLookup = userLookup;
        this.reservationService = reservationService;
        this.couponService = couponService;
        this.orderRepository = orderRepository;
        this.stateMachine = stateMachine;
        this.idempotencyRepository = idempotencyRepository;
        this.documentNumbers = documentNumbers;
        this.views = views;
        this.properties = properties;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Override
    @Transactional(readOnly = true)
    public CheckoutPreviewResponse preview(String userPublicId, CheckoutPreviewRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        CheckoutQuote quote = calculator.calculate(user, cartStore.lines(user.getId()), request.addressId(),
                request.serviceLevel(), request.couponCode(), false);
        return views.preview(quote, rewards(user, quote.price(), request.redeemPoints(), request.useStoreCredit()));
    }

    @Override
    public PlacedOrder placeOrder(String userPublicId, String idempotencyKey, CreateOrderRequest request) {
        String requestHash = hash(request);
        Optional<PlacedOrder> earlier = findEarlier(userPublicId, idempotencyKey, requestHash);
        if (earlier.isPresent()) {
            return earlier.get();
        }
        // Numbered outside the transaction: numbering uses a second connection, and waiting for one while
        // holding locks could exhaust the pool. A failed order only leaves a gap in the numbers.
        String orderNumber = documentNumbers.next(DocumentNumberService.DocumentType.ORDER);
        for (int attempt = 1; ; attempt++) {
            try {
                OrderResponse created = transactions.execute(status ->
                        create(userPublicId, idempotencyKey, requestHash, orderNumber, request));
                return new PlacedOrder(created, false);
            } catch (DataIntegrityViolationException ex) {
                // Most likely a concurrent request with the same key was first.
                return findEarlier(userPublicId, idempotencyKey, requestHash).orElseThrow(() -> ex);
            } catch (PessimisticLockingFailureException ex) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw ex;
                }
                log.warn("Lock contention while placing order {} (attempt {} of {})", orderNumber, attempt, MAX_ATTEMPTS);
            }
        }
    }

    private OrderResponse create(String userPublicId, String idempotencyKey, String requestHash, String orderNumber,
                                 CreateOrderRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        Instant now = Instant.now(clock);
        IdempotencyRecord key = idempotencyRepository.saveAndFlush(IdempotencyRecord.start(IDEMPOTENCY_SCOPE, userPublicId,
                idempotencyKey, requestHash, now.plus(properties.idempotencyKeyTtl())));
        // The cart lock also makes a user's own orders run one at a time, which the next check, first-order
        // coupons and per-user coupon limits rely on.
        Cart cart = cartStore.lockForUser(user);
        if (orderRepository.countByUserIdAndStatus(user.getId(), OrderStatus.PENDING_PAYMENT) >= properties.maxPendingPerUser()) {
            throw new ConflictException(ErrorCode.TOO_MANY_PENDING_ORDERS,
                    "You have too many unpaid orders. Pay for one, or wait for it to expire.");
        }
        CheckoutQuote quote = calculator.calculate(user, cartStore.takeAll(cart), request.addressId(),
                request.serviceLevel(), request.couponCode(), true);
        PriceBreakdown price = quote.price();
        if (!price.total().isPositive()) {
            throw new BusinessRuleException("The order total must be more than zero.");
        }
        CheckoutRewards.Applied rewards = rewards(user, price, request.redeemPoints(), request.useStoreCredit());
        if (rewards.amountDue().toMajor().compareTo(request.expectedTotal()) != 0) {
            throw new ConflictException(ErrorCode.CHECKOUT_TOTAL_CHANGED, "The total is now " + rewards.amountDue()
                    + ". Review the new total and confirm again.");
        }
        ReservationResult hold = reservationService.reserve(orderNumber, quote.lines().stream()
                .map(line -> new ReservationLine(line.variant().id(), line.quantity())).toList());
        CustomerOrder order = new CustomerOrder(orderNumber, user.getId(), ShippingAddress.copyOf(quote.address()), price,
                quote.shipping(), quote.parcel(), hold.expiresAt());
        for (int i = 0; i < quote.lines().size(); i++) {
            order.addItem(quote.lines().get(i).variant(), quote.lines().get(i).quantity(), price.lines().get(i));
        }
        order.applyRewards(rewards.pointsRedeemed(), rewards.pointsDiscount(), rewards.storeCredit());
        orderRepository.saveAndFlush(order);
        stateMachine.created(order, OrderActor.customer(userPublicId));
        if (rewards.any()) {
            checkoutRewards.redeem(user.getId(), order.getId(), rewards);
        }
        if (price.coupon() != null) {
            couponService.redeem(price.coupon().id(), user.getId(), order.getId(), price.couponDiscount());
        }
        key.complete(HttpStatus.CREATED.value(), null, order.getPublicId());
        log.info("Order {} placed by user {}: {}", orderNumber, userPublicId, order.total());
        return views.order(order);
    }

    private CheckoutRewards.Applied rewards(User user, PriceBreakdown price, Long redeemPoints, Boolean useStoreCredit) {
        Money goods = price.itemsSubtotal().minus(price.itemDiscount()).minus(price.comboDiscount())
                .minus(price.couponDiscount());
        return checkoutRewards.quote(user.getId(), price.total(), goods, redeemPoints,
                Boolean.TRUE.equals(useStoreCredit));
    }

    private Optional<PlacedOrder> findEarlier(String userPublicId, String idempotencyKey, String requestHash) {
        return transactions.execute(status -> idempotencyRepository
                .findByScopeAndOwnerReferenceAndIdempotencyKey(IDEMPOTENCY_SCOPE, userPublicId, idempotencyKey)
                .map(record -> {
                    User user = userLookup.requireActiveCaller(userPublicId);
                    if (!record.matchesRequest(requestHash)) {
                        throw new BusinessRuleException(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                                "This Idempotency-Key was already used for a different request.");
                    }
                    CustomerOrder order = orderRepository.findByPublicIdAndUserId(record.getResourcePublicId(), user.getId())
                            .orElseThrow(() -> new IllegalStateException("No order for idempotency record " + record.getPublicId()));
                    return new PlacedOrder(views.order(order), true);
                }));
    }

    /**
     * SHA-256 of the normalised request, so that "58.4" and "58.40" count as the same request.
     */
    private static String hash(CreateOrderRequest request) {
        String coupon = request.couponCode() == null ? "" : CouponServiceImpl.normalize(request.couponCode());
        String canonical = String.join("\n", request.addressId(), request.serviceLevel().name(), coupon,
                request.expectedTotal().stripTrailingZeros().toPlainString());
        long points = request.redeemPoints() == null ? 0 : request.redeemPoints();
        if (points > 0 || Boolean.TRUE.equals(request.useStoreCredit())) {
            // Only then, so keys from before rewards existed still match.
            canonical += "\n" + points + "\n" + Boolean.TRUE.equals(request.useStoreCredit());
        }
        return Sha256.hex(canonical);
    }
}
