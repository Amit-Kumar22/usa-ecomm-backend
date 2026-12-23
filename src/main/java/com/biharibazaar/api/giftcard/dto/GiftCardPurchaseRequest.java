package com.biharibazaar.api.giftcard.dto;

import com.biharibazaar.api.payment.domain.PaymentPlatform;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(name = "GiftCardPurchaseRequest")
public record GiftCardPurchaseRequest(
        @Schema(example = "50.00") @NotNull @DecimalMin("1.00") @Digits(integer = 6, fraction = 2) BigDecimal amount,
        @Schema(description = "Who gets the code by email; can be the buyer") @NotBlank @Email @Size(max = 254)
        String recipientEmail,
        @Size(max = 80) String recipientName,
        @Size(max = 80) String senderName,
        @Size(max = 500) String message,
        @Schema(description = "WEB (default) or ANDROID, for PayPal's return address") PaymentPlatform platform
) {
}
