package com.biharibazaar.api.rewards.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;

import java.time.Instant;

/**
 * A customer's points and store credit balances and referral code. Changed only through {@code WalletService}.
 */
@Getter
@Entity
@Table(name = "reward_wallets")
public class RewardWallet {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "points_balance", nullable = false)
    private long pointsBalance;

    @Column(name = "credit_balance_minor", nullable = false)
    private long creditBalanceMinor;

    @Column(name = "referral_code", nullable = false, length = 16)
    private String referralCode;

    @Column(name = "referred_by_user_id")
    private Long referredByUserId;

    @Column(name = "referral_rewarded", nullable = false)
    private boolean referralRewarded;

    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected RewardWallet() {
    }

    public long balance(RewardKind kind) {
        return kind == RewardKind.POINTS ? pointsBalance : creditBalanceMinor;
    }

    /** Returns the new balance. */
    long apply(RewardKind kind, long amount, boolean activity, Instant now) {
        long next = balance(kind) + amount;
        if (next < 0) {
            throw new IllegalStateException("Balance would go below zero");
        }
        if (kind == RewardKind.POINTS) {
            pointsBalance = next;
        } else {
            creditBalanceMinor = next;
        }
        if (activity) {
            lastActivityAt = now;
        }
        updatedAt = now;
        return next;
    }

    public void referredBy(Long referrerId, Instant now) {
        this.referredByUserId = referrerId;
        this.updatedAt = now;
    }

    public void markReferralRewarded(Instant now) {
        this.referralRewarded = true;
        this.updatedAt = now;
    }
}
