package com.biharibazaar.api.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code resend-otp} and {@code forgot-password}.
 */
@Schema(name = "EmailRequest")
public record EmailRequest(
        @Schema(example = "asha@example.com") @NotBlank @Email @Size(max = 254) String email
) {
}
