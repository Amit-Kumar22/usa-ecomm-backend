package com.biharibazaar.api.giftcard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DisableGiftCardRequest(@NotBlank @Size(max = 300) String reason) {
}
