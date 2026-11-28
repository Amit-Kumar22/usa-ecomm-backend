package com.biharibazaar.api.admin.dto;

import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.Set;

@Schema(name = "AdminUser", description = "User as seen by staff")
public record AdminUserResponse(
        @Schema(example = "4f1c2a9e-7b1d-4c55-9a0e-2d3c4b5a6f70") String publicId,
        @Schema(example = "asha@example.com") String email,
        @Schema(example = "Asha Kumari") String fullName,
        @Schema(example = "+14155550123") String phone,
        @Schema(example = "ACTIVE") UserStatus status,
        @Schema(example = "[\"CUSTOMER\"]") Set<Role> roles,
        @Schema(example = "true") boolean emailVerified,
        Instant emailVerifiedAt,
        @Schema(example = "false") boolean marketingOptIn,
        @Schema(example = "true") boolean hasPassword,
        @Schema(example = "false") boolean googleLinked,
        @Schema(example = "0") int failedLoginAttempts,
        Instant lockedUntil,
        @Schema(example = "Chargeback abuse") String blockedReason,
        Instant lastLoginAt,
        Instant createdAt,
        Instant updatedAt,
        Instant deletedAt
) {
}
