package com.biharibazaar.api.giftcard.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.giftcard.domain.GiftCardPurchaseStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "GiftCardPurchase")
public record GiftCardPurchaseResponse(String purchaseId, MoneyResponse amount, GiftCardPurchaseStatus status,
                                       String recipientEmail, String recipientName, String paypalOrderId,
                                       @Schema(description = "Open it to pay; only when just created") String approveUrl,
                                       @Schema(description = "Last 4 of the card once paid") String cardLast4,
                                       Instant paidAt, Instant createdAt) {
}
