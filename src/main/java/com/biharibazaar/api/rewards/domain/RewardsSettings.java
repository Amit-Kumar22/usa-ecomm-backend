package com.biharibazaar.api.rewards.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;

import java.time.Instant;

/**
 * The single row of rewards rules, edited by staff.
 */
@Getter
@Entity
@Table(name = "rewards_settings")
public class RewardsSettings {

    public static final long ID = 1L;

    @Id
    private Long id;

    @Column(name = "points_enabled", nullable = false)
    private boolean pointsEnabled;

    @Column(name = "earn_points_per_dollar", nullable = false)
    private int earnPointsPerDollar;

    @Column(name = "redeem_points_per_dollar", nullable = false)
    private int redeemPointsPerDollar;

    @Column(name = "min_redeem_points", nullable = false)
    private int minRedeemPoints;

    @Column(name = "max_redeem_percent", nullable = false)
    private int maxRedeemPercent;

    @Column(name = "expire_after_inactive_days")
    private Integer expireAfterInactiveDays;

    @Column(name = "store_credit_enabled", nullable = false)
    private boolean storeCreditEnabled;

    @Column(name = "referral_enabled", nullable = false)
    private boolean referralEnabled;

    @Column(name = "referrer_reward_points", nullable = false)
    private int referrerRewardPoints;

    @Column(name = "referee_reward_points", nullable = false)
    private int refereeRewardPoints;

    @Column(name = "referral_min_order_minor", nullable = false)
    private long referralMinOrderMinor;

    @Column(name = "restore_on_full_refund", nullable = false)
    private boolean restoreOnFullRefund;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @Version
    private long version;

    protected RewardsSettings() {
    }

    public void update(Values v, String staffId, Instant now) {
        this.pointsEnabled = v.pointsEnabled();
        this.earnPointsPerDollar = v.earnPointsPerDollar();
        this.redeemPointsPerDollar = v.redeemPointsPerDollar();
        this.minRedeemPoints = v.minRedeemPoints();
        this.maxRedeemPercent = v.maxRedeemPercent();
        this.expireAfterInactiveDays = v.expireAfterInactiveDays();
        this.storeCreditEnabled = v.storeCreditEnabled();
        this.referralEnabled = v.referralEnabled();
        this.referrerRewardPoints = v.referrerRewardPoints();
        this.refereeRewardPoints = v.refereeRewardPoints();
        this.referralMinOrderMinor = v.referralMinOrderMinor();
        this.restoreOnFullRefund = v.restoreOnFullRefund();
        this.updatedBy = staffId;
        this.updatedAt = now;
    }

    public record Values(boolean pointsEnabled, int earnPointsPerDollar, int redeemPointsPerDollar, int minRedeemPoints,
                         int maxRedeemPercent, Integer expireAfterInactiveDays, boolean storeCreditEnabled,
                         boolean referralEnabled, int referrerRewardPoints, int refereeRewardPoints,
                         long referralMinOrderMinor, boolean restoreOnFullRefund) {
    }
}
