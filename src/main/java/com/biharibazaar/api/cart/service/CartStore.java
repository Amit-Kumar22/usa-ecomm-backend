package com.biharibazaar.api.cart.service;

import com.biharibazaar.api.cart.config.CartProperties;
import com.biharibazaar.api.cart.domain.Cart;
import com.biharibazaar.api.cart.domain.CartItem;
import com.biharibazaar.api.cart.repository.CartRepository;
import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.user.domain.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Locked access to carts, shared by the cart API and checkout. Callers must run at READ COMMITTED:
 * after waiting for the lock they then see what the previous holder committed.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ApiException.class)
public class CartStore {

    private final CartRepository cartRepository;
    private final StorefrontCatalog catalog;
    private final CartProperties properties;
    private final Clock clock;

    public List<CartLine> lines(Long userId) {
        return cartRepository.findByUserId(userId).map(CartStore::toLines).orElse(List.of());
    }

    /**
     * Locks the user's cart until the transaction ends, creating it when missing.
     */
    public Cart lockForUser(User user) {
        return cartRepository.findByUserIdForUpdate(user.getId()).orElseGet(() -> {
            cartRepository.insertForUserIfAbsent(UUID.randomUUID().toString(), user.getId(), Instant.now(clock),
                    user.getPublicId());
            return cartRepository.findByUserIdForUpdate(user.getId())
                    .orElseThrow(() -> new IllegalStateException("Cart of user " + user.getPublicId() + " was not created"));
        });
    }

    public List<CartLine> takeAll(Cart lockedCart) {
        List<CartLine> lines = toLines(lockedCart);
        lockedCart.clear(Instant.now(clock));
        return lines;
    }

    /**
     * Adds lines to a locked cart. Quantities are summed up to the per-order limit, and new lines beyond the
     * cart's size limit are skipped. Stock is not checked here, because reading the cart reports it.
     *
     * @param acceptedPrices price to record for new lines; the current price is used when absent
     */
    public void addAll(Cart lockedCart, List<CartLine> lines, Map<Long, Money> acceptedPrices) {
        Instant now = Instant.now(clock);
        Map<Long, StorefrontVariant> variants = catalog.variantsByIds(lines.stream().map(CartLine::variantId).toList());
        for (CartLine line : lines) {
            StorefrontVariant variant = variants.get(line.variantId());
            Optional<CartItem> existing = lockedCart.item(line.variantId());
            if (variant == null || (existing.isEmpty() && lockedCart.getItems().size() >= properties.maxLines())) {
                continue;
            }
            int quantity = Math.min(existing.map(CartItem::getQuantity).orElse(0) + line.quantity(),
                    variant.maxQtyPerOrder());
            Money price = existing.map(CartItem::getAcceptedPrice)
                    .orElseGet(() -> acceptedPrices.getOrDefault(line.variantId(), variant.price()));
            lockedCart.put(line.variantId(), quantity, price, now);
        }
    }

    private static List<CartLine> toLines(Cart cart) {
        return cart.getItems().stream().map(item -> new CartLine(item.getVariantId(), item.getQuantity())).toList();
    }
}
