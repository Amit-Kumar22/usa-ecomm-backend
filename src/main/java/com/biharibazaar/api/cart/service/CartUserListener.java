package com.biharibazaar.api.cart.service;

import com.biharibazaar.api.cart.repository.CartRepository;
import com.biharibazaar.api.cart.repository.WishlistRepository;
import com.biharibazaar.api.user.domain.UserAccessRevokedEvent;
import com.biharibazaar.api.user.domain.UserSignedInEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.Instant;

/**
 * Keeps carts and wishlists in step with account events.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CartUserListener {

    private final CartService cartService;
    private final CartRepository cartRepository;
    private final WishlistRepository wishlistRepository;
    private final Clock clock;

    /**
     * Runs once the sign-in has committed. A failed merge never fails the sign-in: the guest cart is
     * still there, and the client can retry with {@code POST /cart/merge}.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSignIn(UserSignedInEvent event) {
        try {
            cartService.merge(event.userPublicId(), event.guestCartToken());
        } catch (RuntimeException ex) {
            log.warn("Could not merge the guest cart into the cart of user {}", event.userPublicId(), ex);
        }
    }

    @EventListener
    public void onAccessRevoked(UserAccessRevokedEvent event) {
        if (event.cause() == UserAccessRevokedEvent.Cause.DELETED) {
            cartRepository.findByUserIdForUpdate(event.user().getId()).ifPresent(cartRepository::delete);
            wishlistRepository.removeAll(event.user().getId(), Instant.now(clock));
        }
    }
}
