package com.biharibazaar.api.payment.dto;

import com.biharibazaar.api.payment.domain.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "PayPalPayment")
public record PaymentResponse(
        @Schema(example = "5O190127TN364715T") String paypalOrderId,
        @Schema(description = "Open this in the app's in-app browser", example = "https://www.sandbox.paypal.com/checkoutnow?token=5O190127TN364715T")
        String approveUrl,
        @Schema(example = "CREATED") PaymentStatus status
) {
}
