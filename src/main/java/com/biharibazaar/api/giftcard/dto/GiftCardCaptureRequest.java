package com.biharibazaar.api.giftcard.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "GiftCardCaptureRequest")
public record GiftCardCaptureRequest(@Schema(description = "The token PayPal added to the return URL") @NotBlank
                                     @Size(max = 64) String paypalOrderId) {
}
