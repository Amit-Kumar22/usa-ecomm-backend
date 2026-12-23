package com.biharibazaar.api.giftcard.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.giftcard.domain.GiftCardStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "GiftCard", description = "The code itself is never shown again after issuing; codeLast4 identifies it")
public record GiftCardResponse(String giftCardId, @Schema(example = "QR7X") String codeLast4, MoneyResponse amount,
                               GiftCardStatus status, boolean expired, @Schema(example = "ADMIN") String source,
                               Instant expiresAt, String recipientEmail, String recipientName,
                               String senderName, String message, String note, String redeemedByUserId,
                               Instant redeemedAt, String disabledReason, Instant createdAt) {
}
