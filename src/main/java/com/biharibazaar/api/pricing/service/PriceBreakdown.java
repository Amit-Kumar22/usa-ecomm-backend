package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.money.Money;

import java.math.BigDecimal;
import java.util.List;

/**
 * A fully priced order in USD. The total always equals
 * {@code itemsSubtotal - itemDiscount - comboDiscount - couponDiscount + shippingFee + packagingFee + importDuties +
 * customsFees + salesTax}, and the line amounts add up to the order amounts exactly.
 *
 * @param itemsSubtotal goods at regular prices
 * @param itemDiscount  difference between regular and selling prices
 * @param lines         in the order of the request's lines
 */
public record PriceBreakdown(Money itemsSubtotal, Money itemDiscount, Money comboDiscount, Money couponDiscount,
                             Money shippingFee,
                             boolean freeShippingApplied, Money packagingFee, Money importDuties, Money customsFees,
                             Money salesTax, Money total, AppliedCoupon coupon, List<ComboDiscountSource.AppliedCombo> combos,
                             List<Line> lines) {

    /**
     * @param net goods value after all discounts, which is also the customs value
     */
    public record Line(Long variantId, Money comboDiscount, Money couponDiscount, Money net, BigDecimal dutyRatePercent, Money importDuty) {
    }

    /** The coupon used, or null without one. */
    public record AppliedCoupon(Long id, String code) {
    }
}
