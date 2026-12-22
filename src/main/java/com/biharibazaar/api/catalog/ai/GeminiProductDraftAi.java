package com.biharibazaar.api.catalog.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Google Gemini API, {@code POST /v1beta/models/{model}:generateContent} with inline images and a JSON
 * schema ({@code generationConfig.responseJsonSchema}). The key goes in the {@code x-goog-api-key} header
 * and is never logged; neither are the photos or the answer.
 */
@Slf4j
public class GeminiProductDraftAi implements ProductDraftAi {

    private static final Set<String> BLOCKED_FINISH = Set.of("SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT",
            "SPII", "IMAGE_SAFETY", "LANGUAGE");

    private final RestClient http;
    private final AiDraftProperties.Gemini properties;
    private final ObjectMapper objectMapper;

    public GeminiProductDraftAi(RestClient http, AiDraftProperties.Gemini properties, ObjectMapper objectMapper) {
        this.http = http;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String label() {
        return "gemini / " + properties.model() + (properties.hasFallback() ? ", backup " + properties.fallbackModel() : "");
    }

    /**
     * Tries the main model, then the fallback model once when the main one is busy, fails or times out.
     */
    @Override
    public JsonNode generate(String instructions, String text, List<Image> images, Map<String, Object> schema) {
        Map<String, Object> body = body(instructions, text, images, schema);
        try {
            return generate(properties.model(), body);
        } catch (AiDraftException ex) {
            boolean retryable = ex.reason() == AiDraftException.Reason.BUSY
                    || ex.reason() == AiDraftException.Reason.UNAVAILABLE;
            if (!retryable || !properties.hasFallback()) {
                throw ex;
            }
            log.warn("Gemini model {} failed ({}); trying backup model {}", properties.model(), ex.getMessage(),
                    properties.fallbackModel());
            return generate(properties.fallbackModel(), body);
        }
    }

    private JsonNode generate(String model, Map<String, Object> body) {
        Answer answer = call(model, body);
        if (answer.status() / 100 != 2) {
            throw failure(answer);
        }
        JsonNode root = parse(answer.body());
        String blockReason = root.path("promptFeedback").path("blockReason").asText("");
        if (!blockReason.isEmpty()) {
            log.warn("Gemini blocked a product draft request ({})", blockReason);
            throw new AiDraftException(AiDraftException.Reason.BLOCKED, "Blocked: " + blockReason);
        }
        JsonNode candidate = root.path("candidates").path(0);
        String finish = candidate.path("finishReason").asText("");
        if (BLOCKED_FINISH.contains(finish)) {
            log.warn("Gemini stopped a product draft ({})", finish);
            throw new AiDraftException(AiDraftException.Reason.BLOCKED, "Stopped: " + finish);
        }
        StringBuilder json = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (!part.path("thought").asBoolean(false) && part.has("text")) {
                json.append(part.path("text").asText());
            }
        }
        JsonNode usage = root.path("usageMetadata");
        log.info("Gemini product draft: model={}, finish={}, promptTokens={}, outputTokens={}", model, finish,
                usage.path("promptTokenCount").asInt(-1), usage.path("candidatesTokenCount").asInt(-1));
        if (json.isEmpty()) {
            throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Empty answer (finish " + finish + ")");
        }
        if ("MAX_TOKENS".equals(finish)) {
            throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Answer was cut off");
        }
        try {
            JsonNode draft = objectMapper.readTree(json.toString());
            if (!draft.isObject()) {
                throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Answer is not a JSON object");
            }
            return draft;
        } catch (IOException ex) {
            throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Answer is not valid JSON", ex);
        }
    }

    private Map<String, Object> body(String instructions, String text, List<Image> images, Map<String, Object> schema) {
        List<Object> parts = new ArrayList<>();
        parts.add(Map.of("text", text));
        Base64.Encoder base64 = Base64.getEncoder();
        for (Image image : images) {
            parts.add(Map.of("inlineData", Map.of("mimeType", image.mimeType(), "data", base64.encodeToString(image.data()))));
        }
        Map<String, Object> generation = new LinkedHashMap<>();
        generation.put("responseMimeType", "application/json");
        generation.put("responseJsonSchema", schema);
        generation.put("temperature", 0.2);
        generation.put("maxOutputTokens", 8192);
        if (properties.thinkingLevel() != null && !properties.thinkingLevel().isBlank()) {
            generation.put("thinkingConfig", Map.of("thinkingLevel", properties.thinkingLevel()));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", instructions))));
        body.put("contents", List.of(Map.of("role", "user", "parts", parts)));
        body.put("generationConfig", generation);
        return body;
    }

    private Answer call(String model, Map<String, Object> body) {
        try {
            return http.post().uri("/v1beta/models/{model}:generateContent", model)
                    .header("x-goog-api-key", properties.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((request, response) -> new Answer(response.getStatusCode().value(),
                            response.getBody().readAllBytes()));
        } catch (RestClientException ex) {
            log.warn("Gemini could not be reached: {}", ex.getClass().getSimpleName());
            throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Gemini could not be reached", ex);
        }
    }

    private AiDraftException failure(Answer answer) {
        JsonNode error = parseQuietly(answer.body()).path("error");
        String status = error.path("status").asText("");
        log.warn("Gemini refused a product draft with HTTP {} ({})", answer.status(), status);
        int code = answer.status();
        if (code == 429) {
            return new AiDraftException(AiDraftException.Reason.BUSY, "Gemini quota or rate limit reached");
        }
        if (code == 400 || code == 401 || code == 403 || code == 404) {
            return new AiDraftException(AiDraftException.Reason.MISCONFIGURED, "Gemini answered HTTP " + code + " " + status);
        }
        return new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Gemini answered HTTP " + code);
    }

    private JsonNode parse(byte[] body) {
        try {
            return objectMapper.readTree(body);
        } catch (IOException ex) {
            throw new AiDraftException(AiDraftException.Reason.UNAVAILABLE, "Gemini answer was not JSON", ex);
        }
    }

    private JsonNode parseQuietly(byte[] body) {
        try {
            JsonNode node = objectMapper.readTree(body);
            return node == null ? objectMapper.missingNode() : node;
        } catch (IOException ex) {
            return objectMapper.missingNode();
        }
    }

    private record Answer(int status, byte[] body) {
    }
}
