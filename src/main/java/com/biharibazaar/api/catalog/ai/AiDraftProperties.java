package com.biharibazaar.api.catalog.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * AI product drafts under {@code app.ai-draft}. Off unless {@code AI_PROVIDER} names a provider and that
 * provider's key is set.
 *
 * @param provider   which AI service fills product drafts
 * @param dailyLimit drafts allowed per day for the whole store (protects the provider quota and bill)
 * @param maxImages  photos sent with one draft request
 */
@Validated
@ConfigurationProperties(prefix = "app.ai-draft")
public record AiDraftProperties(
        @NotNull Provider provider,
        @Min(1) @Max(10000) int dailyLimit,
        @Min(1) @Max(10) int maxImages,
        @Valid @NotNull Gemini gemini
) {

    public enum Provider {
        NONE, GEMINI
    }

    /**
     * Google Gemini API ({@code models/{model}:generateContent}).
     *
     * @param apiKey from Google AI Studio; never logged
     * @param model  e.g. gemini-3.6-flash; must accept images and JSON-schema output
     */
    public record Gemini(
            String apiKey,
            @NotBlank String model,
            @NotBlank String apiUrl,
            @NotNull Duration connectTimeout,
            @NotNull Duration readTimeout
    ) {

        public boolean isConfigured() {
            return apiKey != null && !apiKey.isBlank();
        }

        @Override
        public String toString() {
            return "Gemini[model=" + model + ", apiUrl=" + apiUrl + ", apiKey=" + (isConfigured() ? "****" : "unset") + "]";
        }
    }
}
