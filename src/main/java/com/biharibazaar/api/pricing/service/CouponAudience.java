package com.biharibazaar.api.pricing.service;

/**
 * Who may use a coupon beyond its own rules, such as customer segments. A coupon is usable only when every
 * audience allows it.
 */
public interface CouponAudience {

    boolean allows(Long couponId, Long userId);
}
