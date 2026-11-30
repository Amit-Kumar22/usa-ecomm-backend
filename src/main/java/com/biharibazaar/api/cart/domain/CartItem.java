package com.biharibazaar.api.cart.domain;

import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.common.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;

import java.util.Objects;

/**
 * A cart line. {@code acceptedPrice} is the unit price the shopper last accepted; it is only used to
 * tell them about price changes. The amount charged always comes from the catalog.
 */
@Getter
@Entity
@Table(name = "cart_items")
public class CartItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cart_id", nullable = false, updatable = false)
    private Cart cart;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private Long variantId;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Embedded
    @AttributeOverride(name = "amountMinor", column = @Column(name = "accepted_price_amount_minor", nullable = false))
    @AttributeOverride(name = "currency", column = @Column(name = "accepted_price_currency", nullable = false, length = 3))
    private Money acceptedPrice;

    protected CartItem() {
        // Required by JPA.
    }

    CartItem(Cart cart, Long variantId, int quantity, Money acceptedPrice) {
        this.cart = Objects.requireNonNull(cart);
        this.variantId = Objects.requireNonNull(variantId);
        change(quantity, acceptedPrice);
    }

    void change(int newQuantity, Money newAcceptedPrice) {
        if (newQuantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        this.quantity = newQuantity;
        this.acceptedPrice = Objects.requireNonNull(newAcceptedPrice);
    }
}
