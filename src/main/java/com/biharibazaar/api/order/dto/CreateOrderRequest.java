package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.shipping.domain.ServiceLevel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(name = "CreateOrderRequest", description = "Orders everything in the signed-in user's cart")
public record CreateOrderRequest(
        @Schema(description = "Address publicId", example = "0b6f6c1e-2a8d-4f0a-9c4e-5f1f7a2b3c4d")
        @NotBlank @Size(max = 36) String addressId,
        @Schema(example = "STANDARD") @NotNull ServiceLevel serviceLevel,
        @Schema(description = "Optional", example = "WELCOME10") @Size(max = 32) String couponCode,
        @Schema(description = "pricing.total.amount from the preview the customer accepted. The order is refused if the "
                + "total has changed since then", example = "58.47")
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal expectedTotal,
        @Schema(description = "Loyalty points to use; see rewards.maxRedeemablePoints in the preview", example = "500")
        @jakarta.validation.constraints.Min(0) Long redeemPoints,
        @Schema(description = "Use the store credit balance (gift cards, goodwill)") Boolean useStoreCredit
) {

    public CreateOrderRequest(String addressId, com.biharibazaar.api.shipping.domain.ServiceLevel serviceLevel,
                              String couponCode, BigDecimal expectedTotal) {
        this(addressId, serviceLevel, couponCode, expectedTotal, null, null);
    }
}
