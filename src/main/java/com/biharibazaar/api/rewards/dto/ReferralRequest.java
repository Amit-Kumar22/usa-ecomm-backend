package com.biharibazaar.api.rewards.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "ReferralRequest")
public record ReferralRequest(@Schema(example = "K7M2QX9A") @NotBlank @Size(max = 16) String code) {
}
