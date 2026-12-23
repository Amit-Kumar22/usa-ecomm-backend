package com.biharibazaar.api.giftcard.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "IssuedGiftCard")
public record IssuedGiftCardResponse(
        @Schema(description = "Shown only now. Give it to the customer or keep it safe", example = "ABCD-EFGH-JKLM-NPQR")
        String code,
        GiftCardResponse card
) {
}
