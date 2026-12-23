package com.biharibazaar.api.order.service;

import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;

/**
 * Loyalty points and store credit at checkout. Implemented by the rewards module; both are taken after tax, like a
 * payment, so they lower only what PayPal charges.
 */
public interface CheckoutRewards {

    /** At least this much is always left for PayPal to charge. */
    Money MIN_AMOUNT_DUE = Money.ofMinor(100, Currencies.SELLING);

    /**
     * @param total         the order total before points and credit
     * @param goods         goods after item, combo and coupon discounts, for points earned
     * @param redeemPoints  points the customer wants to use; null or 0 for none
     */
    Applied quote(Long userId, Money total, Money goods, Long redeemPoints, boolean useStoreCredit);

    /** Takes the points and credit for a new order, in its transaction. Fails when the balance changed. */
    void redeem(Long userId, Long orderId, Applied applied);

    /** Gives back what an unpaid order used, when it expires or is cancelled. Repeating it does nothing. */
    void release(Long orderId);

    record Applied(long pointsRedeemed, Money pointsDiscount, Money storeCredit, Money amountDue, Summary summary) {

        public boolean any() {
            return pointsRedeemed > 0 || storeCredit.isPositive();
        }
    }

    /**
     * What the checkout page shows about the customer's rewards.
     *
     * @param maxRedeemablePoints most points this order can use (0 when none)
     * @param pointsToEarn        points this order should earn once delivered
     */
    record Summary(boolean pointsEnabled, long pointsBalance, long maxRedeemablePoints, long minRedeemPoints,
                   int redeemPointsPerDollar, long pointsToEarn, boolean storeCreditEnabled, Money storeCreditBalance) {
    }

    static CheckoutRewards none() {
        return new CheckoutRewards() {
            @Override
            public Applied quote(Long userId, Money total, Money goods, Long redeemPoints, boolean useStoreCredit) {
                Money zero = Money.zero(total.currency());
                return new Applied(0, zero, zero, total, new Summary(false, 0, 0, 0, 100, 0, false, zero));
            }

            @Override
            public void redeem(Long userId, Long orderId, Applied applied) {
            }

            @Override
            public void release(Long orderId) {
            }
        };
    }
}
