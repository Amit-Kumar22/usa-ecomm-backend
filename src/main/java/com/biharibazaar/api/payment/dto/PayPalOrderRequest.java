package com.biharibazaar.api.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(name = "PayPalOrderRequest")
public record PayPalOrderRequest(
        @Schema(description = "The approved PayPal order: data.orderID on the web, the token parameter of the return link "
                + "in the app. Default: the latest payment", example = "5O190127TN364715T")
        @Size(max = 64) String paypalOrderId
) {
}
