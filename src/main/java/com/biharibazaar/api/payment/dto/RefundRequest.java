package com.biharibazaar.api.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(name = "RefundRequest")
public record RefundRequest(
        @Schema(description = "In the captured currency. Leave out to refund everything that is left", example = "10.00")
        @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal amount,
        @Schema(description = "Shown to the customer by PayPal", example = "One pack arrived damaged")
        @NotBlank @Size(max = 255) String reason,
        @Schema(description = "Payment publicId; needed only when the order has more than one payment to refund")
        @Size(max = 36) String paymentId
) {
}
