package com.biharibazaar.api.rewards.domain;

public enum RewardReason {
    EARNED, EARN_REVERSED, REDEEMED, REDEMPTION_RETURNED, EXPIRED, REFERRAL_REFERRER, REFERRAL_REFEREE,
    ADMIN_ADJUSTMENT, GIFT_CARD, RETURN_REFUND;

    /** Counts as activity for the inactivity expiry. */
    public boolean isActivity() {
        return this != EXPIRED && this != EARN_REVERSED;
    }
}
