package com.biharibazaar.api.user.dto;

import com.biharibazaar.api.common.validation.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(name = "UpdateProfileRequest")
public record UpdateProfileRequest(
        @Schema(example = "Asha Kumari") @NotBlank @Size(max = 120) String fullName,
        @Schema(description = "E.164; omit or null to remove", example = "+14155550123")
        @Pattern(regexp = ValidationPatterns.E164_PHONE, message = "must be in E.164 format, e.g. +14155550123")
        String phone
) {
}
