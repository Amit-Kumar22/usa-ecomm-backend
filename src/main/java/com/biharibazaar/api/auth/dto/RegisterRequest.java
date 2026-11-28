package com.biharibazaar.api.auth.dto;

import com.biharibazaar.api.common.validation.ValidationPatterns;
import com.biharibazaar.api.security.password.StrongPassword;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(name = "RegisterRequest")
public record RegisterRequest(
        @Schema(example = "asha@example.com") @NotBlank @Email @Size(max = 254) String email,
        @Schema(description = "10-64 chars with upper, lower, digit and symbol", example = "S3cure!Passw0rd")
        @StrongPassword String password,
        @Schema(example = "Asha Kumari") @NotBlank @Size(max = 120) String fullName,
        @Schema(description = "E.164", example = "+14155550123")
        @Pattern(regexp = ValidationPatterns.E164_PHONE, message = "must be in E.164 format, e.g. +14155550123")
        String phone,
        @Schema(description = "Opt in to marketing email", example = "false") Boolean marketingOptIn
) {

    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", fullName=" + fullName + "]";
    }
}
