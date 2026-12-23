package com.biharibazaar.api.giftcard.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "GiftCardRedeemed")
public record GiftCardRedeemResponse(@Schema(description = "Added to store credit") MoneyResponse amount,
                                     MoneyResponse storeCreditBalance) {
}
