package com.biharibazaar.api.catalog.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The Claude provider against a local stand-in for the Messages API: request shape, answers and errors.
 */
class ClaudeProductDraftAiTest {

    private static final String KEY = "test-claude-key";

    private final ObjectMapper json = new ObjectMapper();
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicReference<String> apiKeyHeader = new AtomicReference<>();
    private final AtomicReference<String> betaHeader = new AtomicReference<>();
    private HttpServer server;
    private int status;
    private String responseBody;
    private ClaudeProductDraftAi ai;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String apiKey = exchange.getRequestHeaders().getFirst("x-api-key");
            String bearer = exchange.getRequestHeaders().getFirst("Authorization");
            apiKeyHeader.set(apiKey != null ? apiKey : bearer == null ? null : bearer.replaceFirst("^Bearer ", ""));
            betaHeader.set(String.join(",", exchange.getRequestHeaders().getOrDefault("anthropic-beta", List.of())));
            byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        AiDraftProperties.Claude properties = new AiDraftProperties.Claude(KEY, "claude-test",
                "http://127.0.0.1:" + server.getAddress().getPort(), "low", 16000, Duration.ofSeconds(5));
        AnthropicClient client = AnthropicOkHttpClient.builder().apiKey(KEY).baseUrl(properties.apiUrl())
                .timeout(properties.timeout()).maxRetries(0).build();
        ai = new ClaudeProductDraftAi(client, properties, json);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private static String message(String stopReason, String text) {
        return """
                {"id":"msg_1","type":"message","role":"assistant","model":"claude-test",
                 "content":[{"type":"text","text":%s}],
                 "stop_reason":"%s","stop_sequence":null,
                 "usage":{"input_tokens":1500,"output_tokens":300}}
                """.formatted(new ObjectMapper().valueToTree(text).toString(), stopReason);
    }

    private JsonNode generate() {
        return ai.generate("rules", "notes", List.of(new ProductDraftAi.Image("image/png", new byte[]{1, 2, 3})),
                Map.of("type", "object", "additionalProperties", false,
                        "properties", Map.of("name", Map.of("type", List.of("string", "null")))));
    }

    @Test
    void sendsPhotosNotesAndSchemaAndReadsTheJson() throws Exception {
        status = 200;
        responseBody = message("end_turn", "{\"name\":\"Thekua\"}");

        assertThat(generate().path("name").asText()).isEqualTo("Thekua");

        JsonNode sent = json.readTree(requestBody.get());
        assertThat(sent.path("model").asText()).isEqualTo("claude-test");
        assertThat(sent.path("system").asText()).isEqualTo("rules");
        assertThat(sent.path("messages").path(0).path("content").path(0).path("source").path("media_type").asText())
                .isEqualTo("image/png");
        assertThat(sent.path("messages").path(0).path("content").path(0).path("source").path("data").asText())
                .isEqualTo("AQID");
        assertThat(sent.path("messages").path(0).path("content").path(1).path("text").asText()).isEqualTo("notes");
        assertThat(sent.path("output_config").path("format").path("type").asText()).isEqualTo("json_schema");
        assertThat(sent.path("output_config").path("format").path("schema").path("additionalProperties").asBoolean())
                .isFalse();
        assertThat(sent.path("output_config").path("effort").asText()).isEqualTo("low");
        assertThat(sent.path("fallbacks").asText()).isEqualTo("default");
        assertThat(apiKeyHeader.get()).isEqualTo(KEY);
        assertThat(betaHeader.get()).contains("server-side-fallback-2026-07-01");
    }

    @Test
    void refusalsAndUnusableAnswersAreReported() {
        status = 200;
        responseBody = message("refusal", "");
        assertThatThrownBy(this::generate).isInstanceOfSatisfying(AiDraftException.class,
                ex -> assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.BLOCKED));

        responseBody = message("max_tokens", "{\"name\":");
        assertThatThrownBy(this::generate).isInstanceOfSatisfying(AiDraftException.class,
                ex -> assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.UNAVAILABLE));

        responseBody = message("schema_enforcement_failed", "");
        assertThatThrownBy(this::generate).isInstanceOfSatisfying(AiDraftException.class,
                ex -> assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.UNAVAILABLE));

        responseBody = message("end_turn", "not json");
        assertThatThrownBy(this::generate).isInstanceOfSatisfying(AiDraftException.class,
                ex -> assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.UNAVAILABLE));
    }

    @Test
    void httpErrorsMapToReasonsWithoutLeakingTheKey() {
        String error = "{\"type\":\"error\",\"error\":{\"type\":\"x\",\"message\":\"nope\"}}";
        responseBody = error;
        status = 429;
        assertThatThrownBy(this::generate).isInstanceOfSatisfying(AiDraftException.class,
                ex -> assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.BUSY));
        status = 529;
        assertThatThrownBy(this::generate).isInstanceOfSatisfying(AiDraftException.class,
                ex -> assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.BUSY));
        status = 401;
        assertThatThrownBy(this::generate).isInstanceOfSatisfying(AiDraftException.class, ex -> {
            assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.MISCONFIGURED);
            assertThat(ex.getMessage()).doesNotContain(KEY);
        });
        status = 400;
        assertThatThrownBy(this::generate).isInstanceOfSatisfying(AiDraftException.class,
                ex -> assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.MISCONFIGURED));
        status = 500;
        assertThatThrownBy(this::generate).isInstanceOfSatisfying(AiDraftException.class,
                ex -> assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.UNAVAILABLE));
    }

    @Test
    void unreachableServiceIsUnavailable() {
        server.stop(0);
        assertThatThrownBy(this::generate).isInstanceOfSatisfying(AiDraftException.class,
                ex -> assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.UNAVAILABLE));
    }
}
