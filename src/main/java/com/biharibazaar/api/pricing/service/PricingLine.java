package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.money.Money;

import java.util.Set;

/**
 * Goods to price.
 *
 * @param regularUnitPrice price before the product-level discount; never below {@code unitPrice}
 */
public record PricingLine(Long variantId, Long productId, Set<Long> categoryIds, String hsCode, int quantity,
                          Money regularUnitPrice, Money unitPrice) {

    public PricingLine {
        if (quantity <= 0 || unitPrice.isNegative() || unitPrice.isGreaterThan(regularUnitPrice)) {
            throw new IllegalArgumentException("Invalid pricing line for variant " + variantId);
        }
    }

    public Money total() {
        return unitPrice.times(quantity);
    }
}
