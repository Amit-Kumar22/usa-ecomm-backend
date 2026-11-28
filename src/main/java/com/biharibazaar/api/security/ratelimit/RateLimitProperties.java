package com.biharibazaar.api.security.ratelimit;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

/**
 * Per-client-IP rate limits under {@code app.rate-limit}. Rules are evaluated in order and the first
 * rule whose method and path pattern match a request applies; requests matching no rule are not limited.
 */
@Validated
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        @Min(1000) long maxTrackedClients,
        @Valid @NotNull List<Rule> rules
) {

    /**
     * @param name     bucket namespace, also logged when a client is throttled
     * @param methods  HTTP methods the rule applies to; empty means all
     * @param patterns Spring path patterns, e.g. {@code /api/v1/auth/login}, {@code /api/v1/public/**}
     * @param capacity requests allowed per {@code period}
     * @param period   refill window
     */
    public record Rule(
            @NotBlank String name,
            @NotNull List<String> methods,
            @NotNull @Size(min = 1) List<@NotBlank String> patterns,
            @Min(1) long capacity,
            @NotNull Duration period
    ) {
    }
}
