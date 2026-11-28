package com.biharibazaar.api.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code refresh} and {@code logout}.
 */
@Schema(name = "RefreshTokenRequest")
public record RefreshTokenRequest(
        @Schema(example = "q5Yb3m2V8u0Jk1sZr7tWc4xN9pLd6fHa2eGiOyRvUoM") @NotBlank @Size(max = 128) String refreshToken
) {

    @Override
    public String toString() {
        return "RefreshTokenRequest[***]";
    }
}
