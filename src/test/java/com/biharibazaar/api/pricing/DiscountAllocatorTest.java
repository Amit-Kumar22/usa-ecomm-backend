package com.biharibazaar.api.pricing;

import com.biharibazaar.api.pricing.service.DiscountAllocator;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DiscountAllocatorTest {

    @Test
    void randomSplitsAreExactFairAndNeverExceedALine() {
        Random random = new Random(20261130);
        for (int run = 0; run < 20_000; run++) {
            long[] weights = random.longs(1 + random.nextInt(50), 0, 200_000).toArray();
            long total = Arrays.stream(weights).sum();
            long discount = total == 0 ? 0 : random.nextLong(total + 1);

            long[] shares = DiscountAllocator.allocate(discount, weights);

            assertThat(Arrays.stream(shares).sum()).isEqualTo(discount);
            for (int i = 0; i < weights.length; i++) {
                assertThat(shares[i]).isBetween(0L, weights[i]);
                if (total > 0) {
                    double exact = (double) discount * weights[i] / total;
                    assertThat(Math.abs(shares[i] - exact)).isLessThan(1.0001);
                }
            }
        }
    }

    @Test
    void leftoverCentsGoToTheLargestRemaindersThenTheFirstLines() {
        assertThat(DiscountAllocator.allocate(100, new long[]{100, 100, 100})).containsExactly(34, 33, 33);
        assertThat(DiscountAllocator.allocate(1, new long[]{0, 1, 5})).containsExactly(0, 0, 1);
        assertThat(DiscountAllocator.allocate(300, new long[]{100, 0, 200})).containsExactly(100, 0, 200);
    }

    @Test
    void rejectsADiscountLargerThanTheGoods() {
        assertThatThrownBy(() -> DiscountAllocator.allocate(301, new long[]{100, 200}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void splitMayExceedWeightsAndFallsBackToEqualShares() {
        assertThat(DiscountAllocator.split(1001, new long[]{1, 1})).containsExactly(501, 500);
        assertThat(DiscountAllocator.split(5, new long[]{0, 0})).containsExactly(3, 2);
        assertThat(DiscountAllocator.split(0, new long[]{0})).containsExactly(0);
    }
}
