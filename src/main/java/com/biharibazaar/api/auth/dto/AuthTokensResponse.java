package com.biharibazaar.api.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "AuthTokens", description = "Send accessToken as 'Authorization: Bearer ...'; exchange refreshToken at /auth/refresh")
public record AuthTokensResponse(
        @Schema(example = "Bearer") String tokenType,
        @Schema(example = "eyJhbGciOiJIUzI1NiJ9...") String accessToken,
        @Schema(example = "2026-11-28T10:30:30Z") Instant accessTokenExpiresAt,
        @Schema(description = "Access token lifetime in seconds", example = "900") long expiresIn,
        @Schema(description = "Single use; every refresh returns a new one", example = "q5Yb3m2V8u0Jk1sZr7tWc4xN9pLd6fHa2eGiOyRvUoM")
        String refreshToken,
        @Schema(example = "2026-12-28T10:15:30Z") Instant refreshTokenExpiresAt
) {

    @Override
    public String toString() {
        return "AuthTokensResponse[***]";
    }
}
