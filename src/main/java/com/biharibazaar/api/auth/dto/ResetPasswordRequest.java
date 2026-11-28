package com.biharibazaar.api.auth.dto;

import com.biharibazaar.api.security.password.StrongPassword;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "ResetPasswordRequest", description = "Also used to accept a staff invitation")
public record ResetPasswordRequest(
        @Schema(description = "Token from the emailed link") @NotBlank @Size(max = 128) String token,
        @Schema(example = "N3w!Passw0rd") @StrongPassword String newPassword
) {

    @Override
    public String toString() {
        return "ResetPasswordRequest[***]";
    }
}
