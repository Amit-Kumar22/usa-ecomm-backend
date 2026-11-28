package com.biharibazaar.api.auth.dto;

import com.biharibazaar.api.user.domain.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "RegistrationResponse", description = "Account created; a 6-digit code was emailed")
public record RegistrationResponse(
        @Schema(example = "4f1c2a9e-7b1d-4c55-9a0e-2d3c4b5a6f70") String publicId,
        @Schema(example = "asha@example.com") String email,
        @Schema(example = "PENDING_VERIFICATION") UserStatus status,
        @Schema(example = "2026-11-28T10:25:30Z") Instant verificationCodeExpiresAt
) {
}
