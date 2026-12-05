package com.biharibazaar.api.cart.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Cart and wishlist limits under {@code app.cart}.
 *
 * @param maxLines         most different variants in one cart
 * @param guestCartTtl     guest carts untouched for this long are deleted
 * @param purgeCron        when idle guest carts are deleted (UTC)
 * @param maxWishlistItems most products in one wishlist
 * @param reminder         the abandoned cart email
 */
@Validated
@ConfigurationProperties(prefix = "app.cart")
public record CartProperties(@Min(1) @Max(200) int maxLines, @NotNull Duration guestCartTtl,
                             @NotBlank String purgeCron, @Min(1) int maxWishlistItems,
                             @NotNull @Valid Reminder reminder) {

    /**
     * One reminder per change of a signed-in customer's cart, only with marketing consent.
     *
     * @param enabled false sends none
     * @param after   how long the cart must be untouched
     * @param maxAge  older carts get no reminder
     * @param cron    when to look for carts (UTC)
     */
    public record Reminder(boolean enabled, @NotNull Duration after, @NotNull Duration maxAge, @NotBlank String cron) {
    }
}
