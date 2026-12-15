package com.biharibazaar.api.inventory;

import com.biharibazaar.api.inventory.service.allocation.FefoAllocator;
import com.biharibazaar.api.inventory.service.allocation.FefoAllocator.Allocation;
import com.biharibazaar.api.inventory.service.allocation.FefoAllocator.Candidate;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FefoAllocatorTest {

    private static final LocalDate D = LocalDate.of(2027, 1, 1);

    @Test
    void takesEarliestExpiryFirstRegardlessOfInputOrder() {
        List<Candidate> candidates = List.of(new Candidate(1, 10, D.plusDays(90)), new Candidate(2, 4, D.plusDays(30)),
                new Candidate(3, 6, D.plusDays(60)));

        assertThat(FefoAllocator.allocate(candidates, 8)).contains(List.of(new Allocation(2, 4), new Allocation(3, 4)));
    }

    @Test
    void usesGoodsWithoutExpiryAfterDatedOnesOldestFirst() {
        List<Candidate> candidates = List.of(new Candidate(7, 5, null), new Candidate(3, 5, null),
                new Candidate(9, 2, D.plusDays(400)));

        assertThat(FefoAllocator.allocate(candidates, 8)).contains(List.of(new Allocation(9, 2), new Allocation(3, 5),
                new Allocation(7, 1)));
    }

    @Test
    void breaksExpiryTiesByBatchId() {
        List<Candidate> candidates = List.of(new Candidate(9, 5, D), new Candidate(4, 5, D));
        assertThat(FefoAllocator.allocate(candidates, 3)).contains(List.of(new Allocation(4, 3)));
    }

    @Test
    void skipsEmptyBatchesAndReturnsEmptyWhenShort() {
        List<Candidate> candidates = List.of(new Candidate(1, 0, D), new Candidate(2, 3, D.plusDays(1)));
        assertThat(FefoAllocator.allocate(candidates, 3)).contains(List.of(new Allocation(2, 3)));
        assertThat(FefoAllocator.allocate(candidates, 4)).isEmpty();
        assertThat(FefoAllocator.total(candidates)).isEqualTo(3);
    }

    @Test
    void rejectsNonPositiveQuantity() {
        assertThatThrownBy(() -> FefoAllocator.allocate(List.of(), 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
