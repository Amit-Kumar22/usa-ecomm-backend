package com.biharibazaar.api.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /auth/email-code}: asks for a 6-digit sign-in code, used for guest (quick) checkout.
 */
@Schema(name = "EmailCodeRequest")
public record EmailCodeRequest(
        @Schema(example = "asha@example.com") @NotBlank @Email @Size(max = 254) String email,
        @Schema(description = "Used only when this email has no account yet. Defaults to the part of the email "
                + "before the @", example = "Asha Kumari")
        @Size(max = 120) String fullName,
        @Schema(description = "Opt in to marketing email. Used only when this email has no account yet", example = "false")
        Boolean marketingOptIn
) {

    @Override
    public String toString() {
        return "EmailCodeRequest[email=" + email + "]";
    }
}
