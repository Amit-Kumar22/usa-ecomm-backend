package com.biharibazaar.api.giftcard.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "GiftCardCodeRequest")
public record GiftCardCodeRequest(@Schema(example = "ABCD-EFGH-JKLM-NPQR") @NotBlank @Size(max = 40) String code) {
}
