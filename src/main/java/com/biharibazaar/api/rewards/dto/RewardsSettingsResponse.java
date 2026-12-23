package com.biharibazaar.api.rewards.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "RewardsSettingsView")
public record RewardsSettingsResponse(boolean pointsEnabled, int earnPointsPerDollar, int redeemPointsPerDollar,
                                      int minRedeemPoints, int maxRedeemPercent, Integer expireAfterInactiveDays,
                                      boolean storeCreditEnabled, boolean referralEnabled, int referrerRewardPoints,
                                      int refereeRewardPoints, MoneyResponse referralMinOrder,
                                      boolean restoreOnFullRefund, Instant updatedAt, String updatedBy) {
}
