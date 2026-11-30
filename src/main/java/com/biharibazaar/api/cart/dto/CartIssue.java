package com.biharibazaar.api.cart.dto;

/**
 * Something the shopper should know about a cart line. All but {@link #PRICE_CHANGED} block checkout.
 */
public enum CartIssue {
    PRICE_CHANGED,
    /** The product is no longer sold. */
    UNAVAILABLE,
    OUT_OF_STOCK,
    /** Some stock, but less than the quantity in the cart. */
    INSUFFICIENT_STOCK,
    MAX_QUANTITY_EXCEEDED;

    public boolean blocksCheckout() {
        return this != PRICE_CHANGED;
    }
}
