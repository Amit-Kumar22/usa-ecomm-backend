package com.biharibazaar.api.cart;

import com.biharibazaar.api.cart.dto.CartIssue;
import com.biharibazaar.api.cart.service.CartLineCheck;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.common.money.Money;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CartLineCheckTest {

    @Test
    void reportsEveryProblemWithALine() {
        Money price = Money.ofMinor(1299, "USD");
        assertThat(CartLineCheck.issues(2, price, variant(true), 5)).isEmpty();
        assertThat(CartLineCheck.issues(2, Money.ofMinor(999, "USD"), variant(true), 5)).containsExactly(CartIssue.PRICE_CHANGED);
        assertThat(CartLineCheck.issues(2, null, variant(true), 0)).containsExactly(CartIssue.OUT_OF_STOCK);
        assertThat(CartLineCheck.issues(12, price, variant(true), 5))
                .containsExactly(CartIssue.INSUFFICIENT_STOCK, CartIssue.MAX_QUANTITY_EXCEEDED);
        assertThat(CartLineCheck.issues(12, null, variant(false), 0)).containsExactly(CartIssue.UNAVAILABLE);
        assertThat(CartIssue.PRICE_CHANGED.blocksCheckout()).isFalse();
    }

    @Test
    void maxQuantityIsTheSmallerOfStockAndLimit() {
        assertThat(CartLineCheck.maxQuantity(variant(true), 4)).isEqualTo(4);
        assertThat(CartLineCheck.maxQuantity(variant(true), 5_000_000_000L)).isEqualTo(10);
        assertThat(CartLineCheck.maxQuantity(variant(true), -1)).isZero();
        assertThat(CartLineCheck.maxQuantity(variant(false), 50)).isZero();
    }

    private static StorefrontVariant variant(boolean purchasable) {
        return new StorefrontVariant(1L, "v", "SKU", "500 g", 2L, "p", "slug", "Thekua", null,
                Money.ofMinor(1299, "USD"), null, 500, 560, null, null, null, "190590", "IN", 10, Set.of(3L), purchasable, null, false);
    }
}
