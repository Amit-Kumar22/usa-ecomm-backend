package com.biharibazaar.api.auth.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

/**
 * Authentication settings under {@code app.auth}. Secrets ({@code jwt.secret},
 * {@code token-hash-secret}, bootstrap admin password) come from environment variables only.
 */
@Validated
@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        @Valid @NotNull Jwt jwt,
        @NotBlank @Size(min = 32, message = "must be at least 32 characters") String tokenHashSecret,
        @NotNull Duration refreshTokenTtl,
        @NotNull Duration passwordResetTtl,
        @NotNull Duration staffInviteTtl,
        @Valid @NotNull Otp otp,
        @Valid @NotNull Lockout lockout,
        @Valid @NotNull Google google,
        @Valid @NotNull BootstrapAdmin bootstrapAdmin
) {

    /**
     * @param secret         HMAC-SHA256 signing key, at least 32 bytes
     * @param issuer         {@code iss} claim written and required on every access token
     * @param accessTokenTtl access token lifetime
     */
    public record Jwt(
            @NotBlank @Size(min = 32, message = "must be at least 32 characters") String secret,
            @NotBlank String issuer,
            @NotNull Duration accessTokenTtl
    ) {
    }

    /**
     * @param ttl             how long a code stays valid
     * @param maxAttempts     wrong guesses allowed per code
     * @param resendCooldown  minimum gap between two codes for the same user
     * @param maxSendsPerHour codes that may be issued to one user in a rolling hour
     */
    public record Otp(
            @NotNull Duration ttl,
            @Min(1) @Max(10) int maxAttempts,
            @NotNull Duration resendCooldown,
            @Min(1) @Max(20) int maxSendsPerHour
    ) {
    }

    public record Lockout(
            @Min(1) int maxFailedAttempts,
            @NotNull Duration duration
    ) {
    }

    /**
     * @param clientIds OAuth client ids (web, Android) accepted in the {@code aud} claim; empty disables Google sign-in
     * @param jwkSetUri Google's signing keys endpoint
     * @param issuers   accepted {@code iss} values
     */
    public record Google(
            @NotNull List<@NotBlank String> clientIds,
            @NotBlank String jwkSetUri,
            @NotNull @Size(min = 1) List<@NotBlank String> issuers
    ) {

        public boolean enabled() {
            return !clientIds.isEmpty();
        }
    }

    /**
     * First SUPER_ADMIN, created on startup when {@code email} is set and no such user exists.
     */
    public record BootstrapAdmin(
            String email,
            String password,
            @NotBlank String fullName
    ) {

        public boolean configured() {
            return email != null && !email.isBlank();
        }
    }
}
