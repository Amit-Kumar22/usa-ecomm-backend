package com.biharibazaar.api.admin.dto;

import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/**
 * Query parameters of {@code GET /admin/users}.
 */
public record AdminUserFilter(
        @Schema(description = "Substring of email, name or phone", example = "asha") @Size(max = 100) String q,
        @Schema(description = "Account status; DELETED accounts are hidden unless requested", example = "ACTIVE")
        UserStatus status,
        @Schema(example = "CUSTOMER") Role role
) {
}
