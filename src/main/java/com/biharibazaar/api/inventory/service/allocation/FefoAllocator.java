package com.biharibazaar.api.inventory.service.allocation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * First-Expiry-First-Out allocation: takes stock from the batch that expires soonest, moving to the
 * next batch only when the earlier one is exhausted. Batches without an expiry date (clothing) come
 * after dated ones and are used oldest first (FIFO). Pure function, so it is unit-tested in isolation.
 */
public final class FefoAllocator {

    private static final Comparator<Candidate> FEFO =
            Comparator.comparing(Candidate::expiryDate, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparingLong(Candidate::batchId);

    private FefoAllocator() {
    }

    /**
     * @return allocations covering exactly {@code quantity}, or empty when the candidates cannot cover it
     */
    public static Optional<List<Allocation>> allocate(List<Candidate> candidates, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        List<Allocation> allocations = new ArrayList<>();
        int remaining = quantity;
        for (Candidate candidate : candidates.stream().sorted(FEFO).toList()) {
            if (remaining == 0) {
                break;
            }
            int take = Math.min(candidate.free(), remaining);
            if (take > 0) {
                allocations.add(new Allocation(candidate.batchId(), take));
                remaining -= take;
            }
        }
        return remaining == 0 ? Optional.of(List.copyOf(allocations)) : Optional.empty();
    }

    public static int total(List<Candidate> candidates) {
        return candidates.stream().mapToInt(c -> Math.max(0, c.free())).sum();
    }

    /**
     * @param expiryDate {@code null} for goods that do not expire
     */
    public record Candidate(long batchId, int free, LocalDate expiryDate) {
    }

    public record Allocation(long batchId, int quantity) {
    }
}
