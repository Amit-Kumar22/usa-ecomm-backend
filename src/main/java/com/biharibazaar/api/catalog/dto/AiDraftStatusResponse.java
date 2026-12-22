package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.catalog.ai.AiProvider;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "AiDraftStatusResponse", description = "Whether AI drafting is available and which AI services the "
        + "admin can pick")
public record AiDraftStatusResponse(
        @Schema(description = "Show the \"Fill with AI\" button only when true") boolean enabled,
        @Schema(description = "Used when the request names no provider; null when off", example = "GEMINI")
        AiProvider defaultProvider,
        @Schema(description = "AI services set up on this server, default first") List<Provider> providers
) {

    @Schema(name = "AiDraftProvider")
    public record Provider(
            @Schema(example = "CLAUDE") AiProvider id,
            @Schema(example = "Claude (Anthropic)") String name,
            @Schema(example = "claude / claude-opus-5-6") String model
    ) {
    }
}
