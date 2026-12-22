package com.biharibazaar.api.catalog.ai;

/**
 * AI services that can fill product drafts. The admin may pick one per request.
 */
public enum AiProvider {
    GEMINI("Google Gemini"),
    CLAUDE("Claude (Anthropic)");

    private final String displayName;

    AiProvider(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
