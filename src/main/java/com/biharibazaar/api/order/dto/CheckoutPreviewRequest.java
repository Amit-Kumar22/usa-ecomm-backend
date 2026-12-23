package com.biharibazaar.api.order.dto;

import com.biharibazaar.api.shipping.domain.ServiceLevel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(name = "CheckoutPreviewRequest", description = "Prices the signed-in user's cart")
public record CheckoutPreviewRequest(
        @Schema(description = "Address publicId", example = "0b6f6c1e-2a8d-4f0a-9c4e-5f1f7a2b3c4d")
        @NotBlank @Size(max = 36) String addressId,
        @Schema(example = "STANDARD") @NotNull ServiceLevel serviceLevel,
        @Schema(description = "Optional", example = "WELCOME10") @Size(max = 32) String couponCode,
        @Schema(description = "Loyalty points to use", example = "500") @jakarta.validation.constraints.Min(0) Long redeemPoints,
        @Schema(description = "Use the store credit balance") Boolean useStoreCredit
) {

    public CheckoutPreviewRequest(String addressId, com.biharibazaar.api.shipping.domain.ServiceLevel serviceLevel,
                                  String couponCode) {
        this(addressId, serviceLevel, couponCode, null, null);
    }
}
