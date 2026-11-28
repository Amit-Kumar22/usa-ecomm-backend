package com.biharibazaar.api.inventory.service;

import java.time.Instant;
import java.util.List;

/**
 * Stock held for an order, per batch, and when the hold lapses unless confirmed.
 */
public record ReservationResult(String orderReference, Instant expiresAt, List<Allocation> allocations) {

    public record Allocation(Long variantId, Long batchId, String batchNo, int quantity) {
    }
}
