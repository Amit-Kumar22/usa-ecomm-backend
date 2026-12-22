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
 * AI product drafts under {@code app.ai-draft}. Off when {@code AI_PROVIDER} is NONE. Otherwise every
 * provider whose key is set can be picked by the admin, and {@code AI_PROVIDER} is the default one.
 *
 * @param provider   default AI service, or NONE to turn drafts off
 * @param dailyLimit drafts allowed per day for the whole store (protects the provider quota and bill)
 * @param maxImages  photos sent with one draft request
 */
@Validated
@ConfigurationProperties(prefix = "app.ai-draft")
public record AiDraftProperties(
        @NotNull Provider provider,
        @Min(1) @Max(10000) int dailyLimit,
        @Min(1) @Max(10) int maxImages,
        @Valid @NotNull Gemini gemini,
        @Valid @NotNull Claude claude
) {

    public enum Provider {
        NONE, GEMINI, CLAUDE
    }

    /**
     * Google Gemini API ({@code models/{model}:generateContent}).
     *
     * @param apiKey from Google AI Studio; never logged
     * @param model         e.g. gemini-3.6-flash; must accept images and JSON-schema output
     * @param fallbackModel tried once when the main model is busy, fails or times out; blank for none
     * @param thinkingLevel low, medium or high (lower answers faster); blank sends none
     */
    public record Gemini(
            String apiKey,
            @NotBlank String model,
            String fallbackModel,
            String thinkingLevel,
            @NotBlank String apiUrl,
            @NotNull Duration connectTimeout,
            @NotNull Duration readTimeout
    ) {

        public boolean isConfigured() {
            return apiKey != null && !apiKey.isBlank();
        }

        public boolean hasFallback() {
            return fallbackModel != null && !fallbackModel.isBlank() && !fallbackModel.equals(model);
        }

        @Override
        public String toString() {
            return "Gemini[model=" + model + ", fallbackModel=" + fallbackModel + ", apiUrl=" + apiUrl + ", apiKey=" + (isConfigured() ? "****" : "unset") + "]";
        }
    }

    /**
     * Claude Messages API through the Anthropic Java SDK.
     *
     * @param apiKey    from the Claude Console; never logged
     * @param model     e.g. claude-opus-5-6
     * @param apiUrl    API base URL
     * @param effort    low, medium, high, xhigh or max (lower answers faster and costs less)
     * @param maxTokens output cap for one draft
     * @param timeout   how long to wait for one answer
     */
    public record Claude(
            String apiKey,
            @NotBlank String model,
            @NotBlank String apiUrl,
            @NotBlank String effort,
            @Min(1024) @Max(64000) long maxTokens,
            @NotNull Duration timeout
    ) {

        public boolean isConfigured() {
            return apiKey != null && !apiKey.isBlank();
        }

        @Override
        public String toString() {
            return "Claude[model=" + model + ", effort=" + effort + ", apiKey=" + (isConfigured() ? "****" : "unset") + "]";
        }
    }
}
