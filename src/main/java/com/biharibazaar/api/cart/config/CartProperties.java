package com.biharibazaar.api.cart.config;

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
 */
@Validated
@ConfigurationProperties(prefix = "app.cart")
public record CartProperties(@Min(1) @Max(200) int maxLines, @NotNull Duration guestCartTtl,
                             @NotBlank String purgeCron, @Min(1) int maxWishlistItems) {
}
