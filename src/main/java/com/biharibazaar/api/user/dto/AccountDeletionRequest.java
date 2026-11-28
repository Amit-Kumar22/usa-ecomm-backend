package com.biharibazaar.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(name = "AccountDeletionRequest")
public record AccountDeletionRequest(
        @Schema(description = "Required when the account has a password; ignored for Google-only accounts",
                example = "S3cure!Passw0rd")
        @Size(max = 128) String currentPassword
) {
}
