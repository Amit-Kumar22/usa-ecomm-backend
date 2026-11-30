package com.biharibazaar.api.pricing.service;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.IntStream;

/**
 * Splits an amount across lines in proportion to their value, to the exact cent, using the largest
 * remainder method.
 */
public final class DiscountAllocator {

    private DiscountAllocator() {
    }

    /**
     * Splits a discount so that no line gets more than it is worth.
     *
     * @param discountMinor between zero and the sum of {@code weights}
     * @param weights       line values in minor units; a weight of zero gets no discount
     */
    public static long[] allocate(long discountMinor, long[] weights) {
        long totalWeight = Arrays.stream(weights).reduce(0L, Math::addExact);
        if (discountMinor < 0 || discountMinor > totalWeight || Arrays.stream(weights).anyMatch(weight -> weight < 0)) {
            throw new IllegalArgumentException("The discount must be between zero and the total of non-negative weights");
        }
        return split(discountMinor, weights);
    }

    /**
     * Splits any amount in proportion to the weights, to the exact cent. Shares may be larger than their
     * weight. When every weight is zero the amount is split evenly.
     */
    public static long[] split(long amountMinor, long[] weights) {
        if (amountMinor < 0 || weights.length == 0 || Arrays.stream(weights).anyMatch(weight -> weight < 0)) {
            throw new IllegalArgumentException("The amount and the weights must not be negative or missing");
        }
        long totalWeight = Arrays.stream(weights).reduce(0L, Math::addExact);
        if (totalWeight == 0) {
            long[] equal = new long[weights.length];
            Arrays.fill(equal, 1);
            return split(amountMinor, equal);
        }
        long[] shares = new long[weights.length];
        if (amountMinor == 0) {
            return shares;
        }
        BigInteger total = BigInteger.valueOf(totalWeight);
        BigInteger[] remainders = new BigInteger[weights.length];
        long left = amountMinor;
        for (int i = 0; i < weights.length; i++) {
            BigInteger[] result = BigInteger.valueOf(amountMinor).multiply(BigInteger.valueOf(weights[i]))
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
