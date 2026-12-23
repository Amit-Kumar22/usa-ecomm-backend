package com.biharibazaar.api.rewards.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "Rewards", description = "A customer's points, store credit and referral code, with the store's rules")
public record RewardsResponse(
        boolean pointsEnabled,
        long pointsBalance,
        @Schema(description = "What the points are worth at checkout") MoneyResponse pointsValue,
        @Schema(example = "1") int earnPointsPerDollar,
        @Schema(example = "100") int redeemPointsPerDollar,
        int minRedeemPoints,
        int maxRedeemPercent,
        @Schema(description = "Null when points never lapse") Integer expireAfterInactiveDays,
        @Schema(description = "When the points lapse without activity; null when they never do") Instant pointsExpireAt,
        boolean storeCreditEnabled,
        MoneyResponse storeCreditBalance,
        Referral referral
) {

    @Schema(name = "RewardsReferral")
    public record Referral(
            boolean enabled,
            @Schema(example = "K7M2QX9A") String code,
            int referrerRewardPoints,
            int refereeRewardPoints,
            @Schema(description = "Goods value the friend's first order needs") MoneyResponse minOrder,
            @Schema(description = "True when this customer joined with someone's code") boolean referred,
            @Schema(description = "Friends whose first order earned this customer a reward") long friendsRewarded
    ) {
    }
}
