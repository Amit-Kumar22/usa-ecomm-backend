package com.biharibazaar.api.giftcard.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "GiftCardCheck")
public record GiftCardCheckResponse(MoneyResponse amount,
                                    @Schema(example = "ACTIVE", description = "ACTIVE, REDEEMED, DISABLED or EXPIRED")
                                    String status,
                                    Instant expiresAt) {
}
