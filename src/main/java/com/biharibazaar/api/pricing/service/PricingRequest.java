package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.shipping.domain.ServiceLevel;

import java.util.List;

/**
 * @param couponCode  optional
 * @param lockCoupon  true when placing an order: locks the coupon so its usage limits hold under concurrency
 * @param shippingFee the provider's price, before free shipping
 */
public record PricingRequest(Long userId, List<PricingLine> lines, String couponCode, boolean lockCoupon,
                             ServiceLevel serviceLevel, Money shippingFee, String stateCode, String zip) {
}
