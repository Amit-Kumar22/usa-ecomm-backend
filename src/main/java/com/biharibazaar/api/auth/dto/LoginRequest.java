package com.biharibazaar.api.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "LoginRequest")
public record LoginRequest(
        @Schema(example = "asha@example.com") @NotBlank @Email @Size(max = 254) String email,
        @Schema(example = "S3cure!Passw0rd") @NotBlank @Size(max = 128) String password
) {

    @Override
    public String toString() {
        return "LoginRequest[email=" + email + "]";
    }
}
