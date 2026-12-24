package com.biharibazaar.api.user.verification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Smarty US address APIs under {@code app.smarty}: a stand-in for USPS while the business has no USPS access.
 * Uses a server-side "secret key" (auth-id + auth-token) from the Smarty account. Blank = off.
 *
 * @param authId    secret key Auth ID
 * @param authToken secret key Auth Token; never logged
 */
@Validated
@ConfigurationProperties(prefix = "app.smarty")
public record SmartyProperties(
        String authId,
        String authToken,
        @NotBlank String streetUrl,
        @NotBlank String zipcodeUrl,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout
) {

    public boolean isConfigured() {
        return authId != null && !authId.isBlank() && authToken != null && !authToken.isBlank();
    }

    @Override
    public String toString() {
        return "SmartyProperties[streetUrl=" + streetUrl + ", credentials=" + (isConfigured() ? "****" : "unset") + "]";
    }
}
