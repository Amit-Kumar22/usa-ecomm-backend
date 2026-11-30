package com.biharibazaar.api.cart.service;

/**
 * A variant (internal id) and quantity taken from or returned to a cart.
 */
public record CartLine(Long variantId, int quantity) {
}
