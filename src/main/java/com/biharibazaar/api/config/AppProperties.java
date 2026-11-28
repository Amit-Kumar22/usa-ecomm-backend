package com.biharibazaar.api.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * Application-specific configuration under the {@code app.*} prefix. Validated at startup so a
 * misconfigured deployment fails fast instead of at the first request.
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @Valid @NotNull Api api,
        @Valid @NotNull Cors cors,
        @Valid @NotNull Security security
) {

    /**
     * @param title              OpenAPI document title
     * @param version            API version shown in OpenAPI
     * @param problemTypeBaseUri prefix of the RFC 7807 {@code type} member; the error slug is appended
     */
    public record Api(
            @NotBlank String title,
            @NotBlank String version,
            @NotBlank String problemTypeBaseUri
    ) {
    }

    /**
     * @param allowedOrigins exact origins of the web storefront and admin console
     */
    public record Cors(
            @NotNull List<@NotBlank String> allowedOrigins,
            @NotNull List<@NotBlank String> allowedMethods,
            @NotNull List<@NotBlank String> allowedHeaders,
            @NotNull List<@NotBlank String> exposedHeaders,
            long maxAgeSeconds
    ) {
    }

    /**
     * @param publicApiDocs when true, OpenAPI JSON and Swagger UI are reachable without authentication
     *                      (local development only); otherwise they require an admin role
     */
    public record Security(boolean publicApiDocs) {
    }
}
