package com.biharibazaar.api.cart.service;

import com.biharibazaar.api.cart.dto.CartIssue;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.money.Money;

import java.util.ArrayList;
import java.util.List;

/**
 * Compares a cart line with the current catalog and stock.
 */
public final class CartLineCheck {

    private CartLineCheck() {
    }

    /**
     * @param acceptedPrice the price last accepted, or null to skip the price check
     */
    public static List<CartIssue> issues(int quantity, Money acceptedPrice, StorefrontVariant variant, long sellable) {
        if (!variant.purchasable()) {
            return List.of(CartIssue.UNAVAILABLE);
        }
        List<CartIssue> issues = new ArrayList<>();
        if (acceptedPrice != null && !acceptedPrice.equals(variant.price())) {
            issues.add(CartIssue.PRICE_CHANGED);
        }
        if (sellable <= 0) {
            issues.add(CartIssue.OUT_OF_STOCK);
        } else if (sellable < quantity) {
            issues.add(CartIssue.INSUFFICIENT_STOCK);
        }
        if (quantity > variant.maxQtyPerOrder()) {
            issues.add(CartIssue.MAX_QUANTITY_EXCEEDED);
        }
        return List.copyOf(issues);
    }

    public static int maxQuantity(StorefrontVariant variant, long sellable) {
        return variant.purchasable() ? (int) Math.clamp(sellable, 0L, (long) variant.maxQtyPerOrder()) : 0;
    }
}
