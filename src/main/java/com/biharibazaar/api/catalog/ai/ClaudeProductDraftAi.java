package com.biharibazaar.api.catalog.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.BadRequestException;
import com.anthropic.errors.NotFoundException;
import com.anthropic.errors.OverloadedException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaBase64ImageSource;
import com.anthropic.models.beta.messages.BetaContentBlock;
import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaJsonOutputFormat;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Claude Messages API through the official Anthropic Java SDK, with base64 photos and a JSON schema
 * ({@code output_config.format}). Server-side refusal fallbacks are on. The key is never logged; neither
 * are the photos or the answer.
 */
@Slf4j
public class ClaudeProductDraftAi implements ProductDraftAi {

    private static final String SCHEMA_ENFORCEMENT_FAILED = "schema_enforcement_failed";

    private final AnthropicClient client;
    private final AiDraftProperties.Claude properties;
    private final ObjectMapper objectMapper;

    public ClaudeProductDraftAi(AnthropicClient client, AiDraftProperties.Claude properties, ObjectMapper objectMapper) {
        this.client = client;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String label() {
        return "claude / " + properties.model();
    }

    @Override
    public JsonNode generate(String instructions, String text, List<Image> images, Map<String, Object> schema) {
        BetaMessage message = call(params(instructions, text, images, schema));
        String stop = message.stopReason().map(BetaStopReason::asString).orElse("");
        log.info("Claude product draft: model={}, stop={}, inputTokens={}, outputTokens={}", properties.model(), stop,
                message.usage().inputTokens(), message.usage().outputTokens());
        if (BetaStopReason.REFUSAL.asString().equals(stop)) {
            throw new AiDraftException(AiDraftException.Reason.BLOCKED, "Refused");
        }
        if (BetaStopReason.MAX_TOKENS.asString().equals(stop)) {
            throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Answer was cut off");
        }
        if (SCHEMA_ENFORCEMENT_FAILED.equals(stop)) {
            throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Answer did not match the schema");
        }
        if (!BetaStopReason.END_TURN.asString().equals(stop)) {
            throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Unexpected stop " + stop);
        }
        String json = null;
        for (BetaContentBlock block : message.content()) {
            if (block.text().isPresent()) {
                json = block.text().get().text();
            }
        }
        if (json == null || json.isBlank()) {
            throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Empty answer");
        }
        try {
            JsonNode draft = objectMapper.readTree(json);
            if (draft == null || !draft.isObject()) {
                throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Answer is not a JSON object");
            }
            return draft;
        } catch (IOException ex) {
            throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Answer is not valid JSON", ex);
        }
    }

    MessageCreateParams params(String instructions, String text, List<Image> images, Map<String, Object> schema) {
        List<BetaContentBlockParam> content = new ArrayList<>();
        Base64.Encoder base64 = Base64.getEncoder();
        for (Image image : images) {
            content.add(BetaContentBlockParam.ofImage(BetaBase64ImageSource.builder()
                    .mediaType(BetaBase64ImageSource.MediaType.of(image.mimeType()))
                    .data(base64.encodeToString(image.data()))
                    .build()));
        }
        content.add(BetaContentBlockParam.ofText(text));
        BetaJsonOutputFormat.Schema.Builder jsonSchema = BetaJsonOutputFormat.Schema.builder();
        schema.forEach((key, value) -> jsonSchema.putAdditionalProperty(key, JsonValue.from(value)));
        return MessageCreateParams.builder()
                .model(properties.model())
                .maxTokens(properties.maxTokens())
                .system(instructions)
                .outputConfig(BetaOutputConfig.builder()
                        .effort(BetaOutputConfig.Effort.of(properties.effort()))
                        .format(BetaJsonOutputFormat.builder().schema(jsonSchema.build()).build())
                        .build())
                .addUserMessageOfContentBlockParams(content)
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault()
                .build();
    }

    private BetaMessage call(MessageCreateParams params) {
        try {
            return client.beta().messages().create(params);
        } catch (RateLimitException | OverloadedException ex) {
            log.warn("Claude is busy for a product draft (HTTP {})", ex.statusCode());
            throw new AiDraftException(AiDraftException.Reason.BUSY, "Claude rate limit or overload", ex);
        } catch (UnauthorizedException | PermissionDeniedException | NotFoundException | BadRequestException ex) {
            log.warn("Claude refused a product draft with HTTP {}", ex.statusCode());
            throw new AiDraftException(AiDraftException.Reason.MISCONFIGURED, "Claude answered HTTP " + ex.statusCode(), ex);
        } catch (AnthropicServiceException ex) {
            log.warn("Claude failed a product draft with HTTP {}", ex.statusCode());
            throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Claude answered HTTP " + ex.statusCode(), ex);
        } catch (AnthropicIoException ex) {
            log.warn("Claude could not be reached: {}", ex.getClass().getSimpleName());
            throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Claude could not be reached", ex);
        }
    }
}
