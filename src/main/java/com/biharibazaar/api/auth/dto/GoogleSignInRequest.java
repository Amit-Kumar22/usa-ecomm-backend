package com.biharibazaar.api.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "GoogleSignInRequest")
public record GoogleSignInRequest(
        @Schema(description = "ID token from Google Identity Services (web) or Credential Manager (Android)")
        @NotBlank @Size(max = 4096) String idToken
) {

    @Override
    public String toString() {
        return "GoogleSignInRequest[***]";
    }
}
