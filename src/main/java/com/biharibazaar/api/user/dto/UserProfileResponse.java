package com.biharibazaar.api.user.dto;

import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.Set;

@Schema(name = "UserProfile", description = "The signed-in user's own profile")
public record UserProfileResponse(
        @Schema(example = "4f1c2a9e-7b1d-4c55-9a0e-2d3c4b5a6f70") String publicId,
        @Schema(example = "asha@example.com") String email,
        @Schema(example = "Asha Kumari") String fullName,
        @Schema(example = "+14155550123") String phone,
        @Schema(example = "ACTIVE") UserStatus status,
        @Schema(example = "true") boolean emailVerified,
        @Schema(example = "[\"CUSTOMER\"]") Set<Role> roles,
        @Schema(example = "false") boolean marketingOptIn,
        @Schema(description = "False for accounts that only use Google sign-in", example = "true") boolean hasPassword,
        @Schema(example = "false") boolean googleLinked,
        @Schema(example = "2026-11-28T10:15:30Z") Instant createdAt,
        @Schema(example = "2026-11-28T10:15:30Z") Instant lastLoginAt
) {
}
