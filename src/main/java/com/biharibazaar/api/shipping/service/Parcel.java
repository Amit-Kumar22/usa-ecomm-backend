package com.biharibazaar.api.shipping.service;

/**
 * The weights of one packed order, in grams.
 */
public record Parcel(int itemsWeightG, int boxWeightG, int volumetricWeightG) {

    /** Actual weight: the items plus the box. */
    public int packageWeightG() {
        return (int) Math.clamp((long) itemsWeightG + boxWeightG, 0, Integer.MAX_VALUE);
    }

    /** What the courier charges for: the larger of actual and volumetric weight. */
    public int chargeableWeightG() {
        return Math.max(packageWeightG(), volumetricWeightG);
    }
}
