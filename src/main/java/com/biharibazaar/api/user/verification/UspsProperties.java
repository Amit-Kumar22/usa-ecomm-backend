package com.biharibazaar.api.user.verification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * USPS APIs under {@code app.usps}. Without a client id and secret the address check stays off.
 *
 * @param clientId     Consumer Key of the app in the USPS Customer Onboarding Portal
 * @param clientSecret Consumer Secret; never logged
 * @param apiUrl       https://apis.usps.com (live) or https://apis-tem.usps.com (USPS test environment)
 */
@Validated
@ConfigurationProperties(prefix = "app.usps")
public record UspsProperties(
        String clientId,
        String clientSecret,
        @NotBlank String apiUrl,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout
) {

    public boolean isConfigured() {
        return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
    }

    @Override
    public String toString() {
        return "UspsProperties[apiUrl=" + apiUrl + ", credentials=" + (isConfigured() ? "****" : "unset") + "]";
    }
}
