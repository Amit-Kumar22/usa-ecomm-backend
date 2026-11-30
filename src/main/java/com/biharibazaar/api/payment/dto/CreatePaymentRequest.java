package com.biharibazaar.api.payment.dto;

import com.biharibazaar.api.payment.domain.PaymentPlatform;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(name = "CreatePayPalPaymentRequest")
public record CreatePaymentRequest(
        @Schema(description = "Chooses the return and cancel URLs", example = "WEB") @NotNull PaymentPlatform platform
) {
}
