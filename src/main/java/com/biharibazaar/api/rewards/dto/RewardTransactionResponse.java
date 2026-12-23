package com.biharibazaar.api.rewards.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.rewards.domain.RewardKind;
import com.biharibazaar.api.rewards.domain.RewardReason;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "RewardTransaction")
public record RewardTransactionResponse(
        String transactionId,
        RewardKind kind,
        RewardReason reason,
        @Schema(description = "Points, or USD cents for STORE_CREDIT; negative when taken") long amount,
        @Schema(description = "The amount as money, for STORE_CREDIT only") MoneyResponse credit,
        long balanceAfter,
        @Schema(description = "Order number, when about an order") String orderNumber,
        String note,
        Instant createdAt
) {
}
