package com.biharibazaar.api.giftcard.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(name = "IssueGiftCardRequest")
public record IssueGiftCardRequest(
        @Schema(example = "25.00") @NotNull @DecimalMin("1.00") @DecimalMax("10000.00") @Digits(integer = 5, fraction = 2)
        BigDecimal amount,
        @Schema(description = "Empty: the gift card settings' validity, or never") Instant expiresAt,
        @Email @Size(max = 254) String recipientEmail,
        @Size(max = 80) String recipientName,
        @Size(max = 80) String senderName,
        @Size(max = 500) String message,
        @Schema(description = "Staff only, e.g. Diwali giveaway") @Size(max = 300) String note,
        @Schema(description = "Email the code to recipientEmail") boolean sendEmail
) {
}
