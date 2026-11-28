package com.biharibazaar.api.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(name = "VerifyEmailRequest")
public record VerifyEmailRequest(
        @Schema(example = "asha@example.com") @NotBlank @Email @Size(max = 254) String email,
        @Schema(example = "482913") @NotBlank @Pattern(regexp = "^\\d{6}$", message = "must be 6 digits") String code
) {

    @Override
    public String toString() {
        return "VerifyEmailRequest[email=" + email + "]";
    }
}
