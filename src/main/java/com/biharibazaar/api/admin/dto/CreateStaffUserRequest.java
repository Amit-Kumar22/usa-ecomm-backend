package com.biharibazaar.api.admin.dto;

import com.biharibazaar.api.common.validation.ValidationPatterns;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;

@Schema(name = "CreateStaffUserRequest",
        description = "Creates a staff account and emails an invitation link to set the password")
public record CreateStaffUserRequest(
        @Schema(example = "ravi@example.com") @NotBlank @Email @Size(max = 254) String email,
        @Schema(example = "Ravi Ranjan") @NotBlank @Size(max = 120) String fullName,
        @Schema(example = "+919876543210")
        @Pattern(regexp = ValidationPatterns.E164_PHONE, message = "must be in E.164 format, e.g. +919876543210")
        String phone,
        @Schema(description = "Any of ADMIN, WAREHOUSE_STAFF, SUPPORT", example = "[\"WAREHOUSE_STAFF\"]")
        @NotEmpty Set<@NotNull Role> roles
) {
}
