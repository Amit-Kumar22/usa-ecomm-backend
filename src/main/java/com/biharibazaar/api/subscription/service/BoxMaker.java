package com.biharibazaar.api.subscription.service;

import com.biharibazaar.api.cart.dto.AddCartItemRequest;
import com.biharibazaar.api.cart.service.CartOwner;
import com.biharibazaar.api.cart.service.CartService;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.pricing.domain.Coupon;
import com.biharibazaar.api.pricing.domain.CouponType;
import com.biharibazaar.api.pricing.repository.CouponRepository;
import com.biharibazaar.api.pricing.service.CouponAudience;
import com.biharibazaar.api.subscription.domain.Subscription;
import com.biharibazaar.api.subscription.domain.SubscriptionBox;
import com.biharibazaar.api.subscription.domain.SubscriptionPlan;
import com.biharibazaar.api.subscription.domain.SubscriptionSettings;
import com.biharibazaar.api.subscription.domain.SubscriptionStatus;
import com.biharibazaar.api.subscription.repository.SubscriptionBoxRepository;
import com.biharibazaar.api.subscription.repository.SubscriptionPlanRepository;
import com.biharibazaar.api.subscription.repository.SubscriptionRepository;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.repository.UserRepository;
import com.biharibazaar.api.user.service.UserRecipients;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Prepares due boxes: a box record and a one-off coupon (committed first), then the items go into the cart and the
 * customer is told. Nothing is charged.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BoxMaker implements CouponAudience {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int BATCH = 100;

    private final SubscriptionService service;
    private final SubscriptionRepository subscriptions;
    private final SubscriptionPlanRepository plans;
    private final SubscriptionBoxRepository boxes;
    private final CouponRepository coupons;
    private final CartService carts;
    private final StorefrontCatalog catalog;
    private final UserRepository users;
    private final UserRecipients recipients;
    private final NotificationService notifications;
    private final TransactionTemplate transactions;
    private final Clock clock;

    /** @return boxes prepared */
    public int prepareDue() {
        SubscriptionSettings settings = transactions.execute(status -> service.currentSettings());
        if (settings == null || !settings.isEnabled()) {
            return 0;
        }
        LocalDate today = service.today();
        int done = 0;
        for (Long id : subscriptions.findDueIds(today, PageRequest.of(0, BATCH))) {
            try {
                if (prepare(id, today, settings)) {
                    done++;
                }
            } catch (RuntimeException ex) {
                log.error("Could not prepare a box for subscription {}", id, ex);
            }
        }
        if (done > 0) {
            log.info("Prepared {} subscription box(es)", done);
        }
        return done;
    }

    /** A coupon made for a box works only for that box's customer. */
    @Override
    public boolean allows(Long couponId, Long userId) {
        return boxes.findByCouponId(couponId)
                .map(box -> subscriptions.findById(box.getSubscriptionId()).map(Subscription::getUserId)
                        .map(owner -> owner.equals(userId)).orElse(false))
                .orElse(true);
    }

    private boolean prepare(Long subscriptionId, LocalDate today, SubscriptionSettings settings) {
        Prepared prepared = transactions.execute(status -> {
            Subscription sub = subscriptions.findByIdForUpdate(subscriptionId).orElseThrow();
            if (sub.getStatus() != SubscriptionStatus.ACTIVE || sub.getNextBoxOn().isAfter(today)) {
                return null;
            }
            SubscriptionPlan plan = plans.findById(sub.getPlanId()).orElseThrow();
            if (!plan.isActive()) {
                sub.pause();
                log.info("Subscription {} paused: its plan is no longer offered", sub.getPublicId());
                return null;
            }
            LocalDate due = sub.getNextBoxOn();
            int number = sub.boxCreated(plan.getIntervalDays());
            Long couponId = null;
            String code = null;
            Instant now = Instant.now(clock);
            Instant validTo = today.plusDays(settings.getPayWithinDays() + 1L).atStartOfDay(SubscriptionService.SHOP_ZONE)
                    .toInstant();
            if (plan.getDiscountPercent().signum() > 0) {
                code = code();
                Set<Long> productIds = catalog.variantsByIds(List.copyOf(plan.getItems().keySet())).values().stream()
                        .map(StorefrontVariant::productId).collect(Collectors.toSet());
                Coupon coupon = coupons.saveAndFlush(new Coupon(code, new Coupon.CouponTerms(
                        "Subscription box " + plan.getName() + " #" + number, CouponType.PERCENTAGE,
                        plan.getDiscountPercent(), null, Money.zero(Currencies.SELLING), null, now, validTo, 1, 1,
                        false, true, Set.of(), productIds)));
                couponId = coupon.getId();
            }
            SubscriptionBox box = boxes.saveAndFlush(new SubscriptionBox(sub.getId(), number, due, couponId, now));
            User user = users.findById(sub.getUserId()).orElseThrow();
            return new Prepared(box.getId(), box.getPublicId(), user.getId(), user.getPublicId(), plan, code,
                    validTo.atZone(SubscriptionService.SHOP_ZONE).toLocalDate().minusDays(1));
        });
        if (prepared == null) {
            return false;
        }
        Map<Long, StorefrontVariant> variants = catalog.variantsByIds(List.copyOf(prepared.plan().getItems().keySet()));
        List<String> added = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        prepared.plan().getItems().forEach((variantId, quantity) -> {
            StorefrontVariant v = variants.get(variantId);
            String label = v == null ? "An item" : v.productName() + " " + v.variantName() + " × " + quantity;
            if (v == null || !v.purchasable()) {
                missing.add(label);
                return;
            }
            try {
                carts.addItem(new CartOwner(prepared.userPublicId(), null), new AddCartItemRequest(v.publicId(), quantity));
                added.add(label);
            } catch (RuntimeException ex) {
                missing.add(label);
            }
        });
        transactions.executeWithoutResult(status -> boxes.findById(prepared.boxId()).orElseThrow()
                .filled(added.size(), missing.size()));
        recipients.forUser(prepared.userId()).ifPresent(recipient -> notifications.sendSubscriptionBox(recipient,
                new NotificationService.SubscriptionBoxReady(prepared.boxPublicId(), prepared.plan().getName(), added,
                        missing, prepared.code(), prepared.plan().getDiscountPercent().stripTrailingZeros().toPlainString(),
                        prepared.payBy())));
        return true;
    }

    private static String code() {
        StringBuilder code = new StringBuilder("BOX-");
        for (int i = 0; i < 8; i++) {
            code.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
        }
        return code.toString();
    }

    private record Prepared(Long boxId, String boxPublicId, Long userId, String userPublicId, SubscriptionPlan plan,
                            String code, LocalDate payBy) {
    }
}
