package com.biharibazaar.api.giftcard.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "GiftCardSettings")
public record GiftCardSettingsResponse(boolean purchaseEnabled, MoneyResponse minAmount, MoneyResponse maxAmount,
                                       List<MoneyResponse> presetAmounts, Integer validityDays,
                                       @Schema(description = "Gift cards can be redeemed only while store credit is "
                                               + "on in the rewards settings") boolean redeemEnabled) {
}
