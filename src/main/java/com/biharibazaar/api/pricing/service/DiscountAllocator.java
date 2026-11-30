package com.biharibazaar.api.pricing.service;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.IntStream;

/**
 * Splits a discount across lines in proportion to their value, to the exact cent, using the largest
 * remainder method. No line gets more discount than it is worth.
 */
public final class DiscountAllocator {

    private DiscountAllocator() {
    }

    /**
     * @param discountMinor between zero and the sum of {@code weights}
     * @param weights       line values in minor units; a weight of zero gets no discount
     */
    public static long[] allocate(long discountMinor, long[] weights) {
        long totalWeight = Arrays.stream(weights).reduce(0L, Math::addExact);
        if (discountMinor < 0 || discountMinor > totalWeight || Arrays.stream(weights).anyMatch(weight -> weight < 0)) {
            throw new IllegalArgumentException("The discount must be between zero and the total of non-negative weights");
        }
        long[] shares = new long[weights.length];
        if (discountMinor == 0) {
            return shares;
        }
        BigInteger total = BigInteger.valueOf(totalWeight);
        BigInteger[] remainders = new BigInteger[weights.length];
        long left = discountMinor;
        for (int i = 0; i < weights.length; i++) {
            BigInteger[] result = BigInteger.valueOf(discountMinor).multiply(BigInteger.valueOf(weights[i]))
                    .divideAndRemainder(total);
            shares[i] = result[0].longValueExact();
            remainders[i] = result[1];
            left -= shares[i];
        }
        // Fewer cents are left than there are non-zero remainders, so each such line gets at most one more.
        int[] order = IntStream.range(0, weights.length).boxed()
                .sorted(Comparator.comparing((Integer i) -> remainders[i]).reversed().thenComparing(i -> i))
                .mapToInt(Integer::intValue).toArray();
        for (int i = 0; i < left; i++) {
            shares[order[i]]++;
        }
        return shares;
    }
}
