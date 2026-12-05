package com.biharibazaar.api.cart.service;

import com.biharibazaar.api.cart.config.CartProperties;
import com.biharibazaar.api.cart.domain.Cart;
import com.biharibazaar.api.cart.domain.CartItem;
import com.biharibazaar.api.cart.repository.CartRepository;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.tx.LockRetryTemplate;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.user.service.UserRecipients;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Emails signed-in customers who left items in their cart, once per change of the cart, and only when they
 * agreed to marketing email.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CartReminderService {

    private static final int BATCH = 100;
    private static final int MAX_ROUNDS = 50;

    private final CartRepository cartRepository;
    private final LockRetryTemplate transactions;
    private final StorefrontCatalog catalog;
    private final UserRecipients userRecipients;
    private final NotificationService notificationService;
    private final CartProperties properties;
    private final Clock clock;

    /**
     * @return reminders queued
     */
    public int remindAbandonedCarts() {
        CartProperties.Reminder reminder = properties.reminder();
        if (!reminder.enabled()) {
            return 0;
        }
        Instant now = Instant.now(clock);
        Instant newest = now.minus(reminder.after());
        Instant oldest = now.minus(reminder.maxAge());
        int sent = 0;
        for (int round = 0; round < MAX_ROUNDS; round++) {
            List<Long> ids = cartRepository.findReminderCandidates(oldest, newest, BATCH);
            for (Long id : ids) {
                if (Boolean.TRUE.equals(transactions.execute(() -> remind(id, oldest, newest)))) {
                    sent++;
                }
            }
            if (ids.size() < BATCH) {
                break;
            }
        }
        if (sent > 0) {
            log.info("Queued {} abandoned cart reminder(s)", sent);
        }
        return sent;
    }

    private boolean remind(Long cartId, Instant oldest, Instant newest) {
        Cart cart = cartRepository.findByIdForUpdate(cartId).orElse(null);
        if (cart == null || cart.getUserId() == null || cart.isReminded()) {
            return false;
        }
        if (cart.getLastActivityAt().isBefore(oldest) || cart.getLastActivityAt().isAfter(newest)) {
            return false;
        }
        cart.reminded();
        Map<Long, StorefrontVariant> variants = catalog.variantsByIds(cart.getItems().stream()
                .map(CartItem::getVariantId).toList());
        List<NotificationService.CartLine> lines = cart.getItems().stream()
                .map(item -> {
                    StorefrontVariant variant = variants.get(item.getVariantId());
                    if (variant == null || !variant.purchasable()) {
                        return null;
                    }
                    return new NotificationService.CartLine(variant.productName() + " (" + variant.variantName() + ")",
                            item.getQuantity(), variant.price().toString());
                })
                .filter(Objects::nonNull)
                .toList();
        if (lines.isEmpty()) {
            return false;
        }
        return userRecipients.forUser(cart.getUserId())
                .map(recipient -> {
                    notificationService.sendAbandonedCart(recipient, new NotificationService.AbandonedCart(
                            cart.getPublicId(), cart.getLastActivityAt(), lines));
                    return true;
                })
                .orElse(false);
    }
}
