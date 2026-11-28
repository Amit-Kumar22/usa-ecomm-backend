package com.biharibazaar.api.inventory.service;

/**
 * One order line to reserve: an internal variant id and a quantity.
 */
public record ReservationLine(Long variantId, int quantity) {

    public ReservationLine {
        if (variantId == null || quantity <= 0) {
            throw new IllegalArgumentException("variantId is required and quantity must be positive");
        }
    }
}
