package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.money.Money;

import java.util.List;

public interface CouponService {

    /**
     * Checks every coupon rule and works out the discount. Must run in a transaction.
     *
     * @param lock keep the coupon locked until the transaction ends, so its usage limits cannot be exceeded
     * @throws com.biharibazaar.api.common.error.BusinessRuleException COUPON_NOT_APPLICABLE with the reason
     */
    default CouponDiscount evaluate(String code, Long userId, List<PricingLine> lines, boolean lock) {
        return evaluate(code, userId, lines, lines.stream().map(line -> Money.zero(line.total().currency())).toList(), lock);
    }

    /**
     * @param priorDiscounts per line, already taken off before the coupon (combo savings); the coupon applies
     *                       to what is left
     */
    CouponDiscount evaluate(String code, Long userId, List<PricingLine> lines, List<Money> priorDiscounts, boolean lock);

    /**
     * Records the use of a coupon by an order. Call it in the transaction that evaluated it with a lock.
     */
    void redeem(Long couponId, Long userId, Long orderId, Money discount);

    /**
     * Gives back the use recorded for an order, if any.
     */
    void release(Long orderId);

    /**
     * @param perLine the discount of each line, in the order of the lines given
     */
    record CouponDiscount(Long couponId, String code, List<Money> perLine) {
    }
}
