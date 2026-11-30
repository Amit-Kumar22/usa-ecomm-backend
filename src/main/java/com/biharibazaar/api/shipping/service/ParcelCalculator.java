package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.shipping.config.ShippingProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Packs an order into one parcel. Volumetric weight is the items' total volume divided by the courier
 * divisor, rounded up. With cm and kg the formula is L x W x H / 5000; mm³ / 5000 gives the same result
 * in grams. An item without dimensions counts with its shipping weight, so it is never treated as if it
 * took no space.
 */
@Component
@RequiredArgsConstructor
public class ParcelCalculator {

    private final ShippingProperties properties;

    public Parcel pack(List<Item> items) {
        long weight = 0;
        long volume = 0;
        for (Item item : items) {
            weight += (long) item.shippingWeightG() * item.quantity();
            long unitVolume = item.lengthMm() == null || item.widthMm() == null || item.heightMm() == null
                    ? (long) item.shippingWeightG() * properties.volumetricDivisor()
                    : (long) item.lengthMm() * item.widthMm() * item.heightMm();
            volume += unitVolume * item.quantity();
        }
        long volumetric = Math.ceilDiv(volume, (long) properties.volumetricDivisor());
        return new Parcel((int) Math.clamp(weight, 0, Integer.MAX_VALUE), properties.boxWeightG(),
                (int) Math.clamp(volumetric, 0, Integer.MAX_VALUE));
    }

    public record Item(int quantity, int shippingWeightG, Integer lengthMm, Integer widthMm, Integer heightMm) {
    }
}
