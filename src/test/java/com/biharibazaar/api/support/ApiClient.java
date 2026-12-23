package com.biharibazaar.api.support;

import com.biharibazaar.api.notification.NotificationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * Small JSON client over {@link TestRestTemplate} plus helpers for common auth flows.
 */
public class ApiClient {

    public static final String PASSWORD = "S3cure!Passw0rd";

    private final TestRestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;

    public ApiClient(TestRestTemplate restTemplate, ObjectMapper objectMapper, NotificationService notificationService) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.notificationService = notificationService;
    }

    public Response get(String path, String accessToken) {
        return exchange(HttpMethod.GET, path, null, accessToken);
    }

    public Response post(String path, Object body) {
        return exchange(HttpMethod.POST, path, body, null);
    }

    public Response post(String path, Object body, String accessToken) {
        return exchange(HttpMethod.POST, path, body, accessToken);
    }

    public Response put(String path, Object body, String accessToken) {
        return exchange(HttpMethod.PUT, path, body, accessToken);
    }

    public Response delete(String path, String accessToken) {
        return exchange(HttpMethod.DELETE, path, null, accessToken);
    }

    public Response exchange(HttpMethod method, String path, Object body, String accessToken) {
        return exchange(method, path, body, accessToken, Map.of());
    }

    public Response exchange(HttpMethod method, String path, Object body, String accessToken,
                             Map<String, String> extraHeaders) {
        HttpHeaders headers = new HttpHeaders();
        extraHeaders.forEach(headers::set);
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(java.util.List.of(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON));
        if (accessToken != null) {
            headers.setBearerAuth(accessToken);
        }
        ResponseEntity<String> response = restTemplate.exchange(path, method, new HttpEntity<>(body, headers), String.class);
        return new Response(response, read(response.getBody()));
    }

    public static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    /**
     * Registers an account and returns the emailed verification code.
     */
    public String register(String email, String password) {
        Response response = post("/api/v1/auth/register",
                Map.of("email", email, "password", password, "fullName", "Test Customer", "phone", "+14155550123"));
        assertThat(response.status()).as(response.raw()).isEqualTo(201);
        return capturedVerificationCode(email);
    }

    public String capturedVerificationCode(String email) {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(notificationService, timeout(2000).atLeastOnce()).sendEmailVerificationCode(
                argThat(recipient -> recipient.email().equals(email)), code.capture(), any(Duration.class));
        return code.getValue();
    }

    public String capturedSignInCode(String email) {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(notificationService, timeout(2000).atLeastOnce()).sendSignInCode(
                argThat(recipient -> recipient.email().equals(email)), code.capture(), any(Duration.class));
        return code.getValue();
    }

    public String capturedPasswordResetToken(String email) {
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(notificationService, timeout(2000).atLeastOnce()).sendPasswordReset(
                argThat(recipient -> recipient.email().equals(email)), token.capture(), any(Duration.class));
        return token.getValue();
    }

    public String capturedStaffInviteToken(String email) {
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(notificationService, timeout(2000).atLeastOnce()).sendStaffInvitation(
                argThat(recipient -> recipient.email().equals(email)), token.capture(), any(Duration.class));
        return token.getValue();
    }

    /**
     * Registers, verifies and returns the session from verification.
     */
    public Tokens registerVerified(String email) {
        String code = register(email, PASSWORD);
        Response verified = post("/api/v1/auth/verify-email", Map.of("email", email, "code", code));
        assertThat(verified.status()).as(verified.raw()).isEqualTo(200);
        return Tokens.of(verified.json());
    }

    public Tokens login(String email, String password) {
        Response response = post("/api/v1/auth/login", Map.of("email", email, "password", password));
        assertThat(response.status()).as(response.raw()).isEqualTo(200);
        return Tokens.of(response.json());
    }

    private JsonNode read(String body) {
        if (body == null || body.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            return objectMapper.readTree(body);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    public record Response(ResponseEntity<String> entity, JsonNode json) {

        public int status() {
            return entity.getStatusCode().value();
        }

        public String errorCode() {
            return json.path("errorCode").asText();
        }

        public String header(String name) {
            return entity.getHeaders().getFirst(name);
        }

        public String raw() {
            return entity.getStatusCode() + " " + entity.getBody();
        }
    }

    public record Tokens(String accessToken, String refreshToken) {

        public static Tokens of(JsonNode json) {
            return new Tokens(json.path("accessToken").asText(), json.path("refreshToken").asText());
        }
    }
}
