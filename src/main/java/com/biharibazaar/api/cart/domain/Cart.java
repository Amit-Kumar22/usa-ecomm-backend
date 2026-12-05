package com.biharibazaar.api.cart.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.money.Money;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A shopping cart owned by exactly one user or one guest token. Every change is made while holding a
 * row lock on the cart, so concurrent requests from several devices are applied one after another.
 */
@Getter
@Entity
@Table(name = "carts")
public class Cart extends BaseEntity {

    @Column(name = "user_id", updatable = false)
    private Long userId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt;

    @Column(name = "reminded_activity_at")
    private Instant remindedActivityAt;

    @OneToMany(mappedBy = "cart", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<CartItem> items = new ArrayList<>();

    protected Cart() {
        // Required by JPA.
    }

    public static Cart forGuest(String tokenHash, Instant now) {
        Cart cart = new Cart();
        cart.tokenHash = Objects.requireNonNull(tokenHash);
        cart.lastActivityAt = now;
        return cart;
    }

    public List<CartItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public Optional<CartItem> item(Long variantId) {
        return items.stream().filter(item -> item.getVariantId().equals(variantId)).findFirst();
    }

    /**
     * Sets the quantity and records {@code price} as accepted by the shopper.
     */
    public void put(Long variantId, int quantity, Money price, Instant now) {
        item(variantId).ifPresentOrElse(existing -> existing.change(quantity, price),
                () -> items.add(new CartItem(this, variantId, quantity, price)));
        touch(now);
    }

    public boolean remove(Long variantId, Instant now) {
        touch(now);
        return items.removeIf(item -> item.getVariantId().equals(variantId));
    }

    public void clear(Instant now) {
        touch(now);
        items.clear();
    }

    public void touch(Instant now) {
        this.lastActivityAt = now;
    }

    /**
     * A cart reminder was handled for the current contents; changing the cart allows another one.
     */
    public void reminded() {
        this.remindedActivityAt = lastActivityAt;
    }

    public boolean isReminded() {
        return lastActivityAt.equals(remindedActivityAt);
    }
}
