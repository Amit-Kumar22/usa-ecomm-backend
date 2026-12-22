package com.biharibazaar.api.catalog.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiProductDraftAiTest {

    private static final String BASE = "https://gemini.test";
    private static final String URL = BASE + "/v1beta/models/gemini-test:generateContent";
    private static final String KEY = "test-key-not-real";

    private final ObjectMapper json = new ObjectMapper();
    private final RestClient.Builder http = RestClient.builder().baseUrl(BASE);
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(http).build();
    private final GeminiProductDraftAi ai = new GeminiProductDraftAi(http.build(),
            new AiDraftProperties.Gemini(KEY, "gemini-test", null, "low", BASE, Duration.ofSeconds(1), Duration.ofSeconds(1)), json);

    @Test
    void sendsPhotosNotesAndSchemaAndReadsTheJsonAnswer() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", KEY))
                .andExpect(jsonPath("$.systemInstruction.parts[0].text").value("rules"))
                .andExpect(jsonPath("$.contents[0].parts[0].text").value("notes"))
                .andExpect(jsonPath("$.contents[0].parts[1].inlineData.mimeType").value("image/png"))
                .andExpect(jsonPath("$.contents[0].parts[1].inlineData.data").value("AQID"))
                .andExpect(jsonPath("$.generationConfig.responseMimeType").value("application/json"))
                .andExpect(jsonPath("$.generationConfig.responseJsonSchema.type").value("object"))
                .andExpect(jsonPath("$.generationConfig.thinkingConfig.thinkingLevel").value("low"))
                .andRespond(withSuccess("""
                        {"candidates":[{"finishReason":"STOP","content":{"parts":[
                          {"text":"thinking...","thought":true},
                          {"text":"{\\"name\\":"},{"text":"\\"Thekua\\"}"}]}}],
                         "usageMetadata":{"promptTokenCount":900,"candidatesTokenCount":300}}""",
                        MediaType.APPLICATION_JSON));

        JsonNode answer = ai.generate("rules", "notes", List.of(new ProductDraftAi.Image("image/png", new byte[]{1, 2, 3})),
                Map.of("type", "object"));

        assertThat(answer.path("name").asText()).isEqualTo("Thekua");
        assertThat(ai.label()).isEqualTo("gemini / gemini-test");
        server.verify();
    }

    @Test
    void quotaErrorsAreBusy() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\"}}"));
        assertReason(AiDraftException.Reason.BUSY);
    }

    @Test
    void aRejectedKeyIsAConfigurationProblemAndTheKeyIsNeverInTheMessage() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":{\"status\":\"PERMISSION_DENIED\"}}"));
        assertThatThrownBy(this::call).isInstanceOfSatisfying(AiDraftException.class, ex -> {
            assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.MISCONFIGURED);
            assertThat(ex.getMessage()).doesNotContain(KEY);
        });
    }

    @Test
    void blockedPromptsAndSafetyStopsAreBlocked() {
        server.expect(requestTo(URL)).andRespond(withSuccess("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}",
                MediaType.APPLICATION_JSON));
        assertReason(AiDraftException.Reason.BLOCKED);

        server.reset();
        server.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"candidates\":[{\"finishReason\":\"IMAGE_SAFETY\",\"content\":{\"parts\":[]}}]}", MediaType.APPLICATION_JSON));
        assertReason(AiDraftException.Reason.BLOCKED);
    }

    @Test
    void outagesCutOffAnswersAndNonJsonAreUnavailable() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertReason(AiDraftException.Reason.UNAVAILABLE);

        server.reset();
        server.expect(requestTo(URL)).andRespond(withException(new java.net.SocketTimeoutException("slow")));
        assertReason(AiDraftException.Reason.UNAVAILABLE);

        server.reset();
        server.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"candidates\":[{\"finishReason\":\"MAX_TOKENS\",\"content\":{\"parts\":[{\"text\":\"{\\\"name\\\":\"}]}}]}",
                MediaType.APPLICATION_JSON));
        assertReason(AiDraftException.Reason.UNAVAILABLE);

        server.reset();
        server.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":\"not json\"}]}}]}",
                MediaType.APPLICATION_JSON));
        assertReason(AiDraftException.Reason.UNAVAILABLE);
    }

    @Test
    void aBusyOrSlowMainModelFallsBackToTheBackupModelOnce() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE);
        MockRestServiceServer backupServer = MockRestServiceServer.bindTo(builder).build();
        GeminiProductDraftAi withBackup = new GeminiProductDraftAi(builder.build(), new AiDraftProperties.Gemini(KEY,
                "gemini-test", "gemini-lite", "low", BASE, Duration.ofSeconds(1), Duration.ofSeconds(1)), json);
        String lite = BASE + "/v1beta/models/gemini-lite:generateContent";
        String answer = "{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":"
                + "\"{\\\"name\\\":\\\"Saree\\\"}\"}]}}]}";

        backupServer.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        backupServer.expect(requestTo(lite)).andRespond(withSuccess(answer, MediaType.APPLICATION_JSON));
        assertThat(withBackup.generate("rules", "notes", List.of(), Map.of()).path("name").asText()).isEqualTo("Saree");
        assertThat(withBackup.label()).isEqualTo("gemini / gemini-test, backup gemini-lite");
        backupServer.verify();

        backupServer.reset();
        backupServer.expect(requestTo(URL)).andRespond(withException(new java.net.SocketTimeoutException("slow")));
        backupServer.expect(requestTo(lite)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThatThrownBy(() -> withBackup.generate("rules", "notes", List.of(), Map.of()))
                .isInstanceOfSatisfying(AiDraftException.class,
                        ex -> assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.BUSY));
        backupServer.verify();

        backupServer.reset();
        backupServer.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> withBackup.generate("rules", "notes", List.of(), Map.of()))
                .as("a key problem is not retried on the backup model")
                .isInstanceOfSatisfying(AiDraftException.class,
                        ex -> assertThat(ex.reason()).isEqualTo(AiDraftException.Reason.MISCONFIGURED));
        backupServer.verify();
    }

    private void assertReason(AiDraftException.Reason reason) {
        assertThatThrownBy(this::call).isInstanceOfSatisfying(AiDraftException.class,
                ex -> assertThat(ex.reason()).isEqualTo(reason));
    }

    private JsonNode call() {
        return ai.generate("rules", "notes", List.of(), Map.of("type", "object"));
    }
}
