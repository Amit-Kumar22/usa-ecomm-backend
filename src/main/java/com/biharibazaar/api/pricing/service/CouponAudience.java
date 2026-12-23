package com.biharibazaar.api.pricing.service;

/**
 * Who may use a coupon beyond its own rules, such as customer segments.
 */
public interface CouponAudience {

    boolean allows(Long couponId, Long userId);

    static CouponAudience anyone() {
        return (couponId, userId) -> true;
    }
}
