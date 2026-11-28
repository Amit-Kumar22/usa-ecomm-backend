package com.biharibazaar.api.auth.dto;

import com.biharibazaar.api.security.password.StrongPassword;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(name = "ChangePasswordRequest")
public record ChangePasswordRequest(
        @Schema(description = "Required when the account already has a password", example = "S3cure!Passw0rd")
        @Size(max = 128) String currentPassword,
        @Schema(example = "N3w!Passw0rd") @StrongPassword String newPassword
) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[***]";
    }
}
