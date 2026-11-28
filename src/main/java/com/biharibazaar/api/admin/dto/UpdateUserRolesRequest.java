package com.biharibazaar.api.admin.dto;

import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.Set;

@Schema(name = "UpdateUserRolesRequest", description = "Replaces the user's roles. SUPER_ADMIN cannot be granted.")
public record UpdateUserRolesRequest(
        @Schema(example = "[\"SUPPORT\"]") @NotEmpty Set<@NotNull Role> roles
) {
}
