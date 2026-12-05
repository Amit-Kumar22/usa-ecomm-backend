package com.biharibazaar.api.notification.push;

import com.biharibazaar.api.notification.delivery.DeliveryException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Firebase Cloud Messaging HTTP v1 API. Tokens are never logged.
 */
@Slf4j
public class FcmPushSender implements PushSender {

    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private static final Duration RENEW_BEFORE_EXPIRY = Duration.ofSeconds(60);

    private final RestClient http;
    private final GoogleServiceAccount account;
    private final String projectId;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final ReentrantLock tokenLock = new ReentrantLock();
    private volatile AccessToken cachedToken;

    public FcmPushSender(RestClient http, GoogleServiceAccount account, String projectId, ObjectMapper objectMapper,
                         Clock clock) {
        this.http = http;
        this.account = account;
        this.projectId = projectId;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public Result send(String token, PushMessage message) {
        AccessToken accessToken = accessToken();
        Map<String, Object> notification = Map.of("title", message.title(), "body", message.body());
        Map<String, Object> fcm = new LinkedHashMap<>();
        fcm.put("token", token);
        fcm.put("notification", notification);
        fcm.put("data", message.data());
        fcm.put("android", Map.of("priority", "HIGH"));
        Answer answer = exchange(() -> http.post().uri("/v1/projects/{project}/messages:send", projectId)
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> headers.setBearerAuth(accessToken.value()))
                .body(Map.of("message", fcm))
                .exchange((request, response) -> new Answer(response.getStatusCode().value(),
                        response.getBody().readAllBytes())));
        if (answer.status() / 100 == 2) {
            return Result.DELIVERED;
        }
        String errorCode = errorCode(answer.body());
        if (answer.status() == 404 || "UNREGISTERED".equals(errorCode) || "SENDER_ID_MISMATCH".equals(errorCode)) {
            return Result.INVALID_TOKEN;
        }
        if (answer.status() == 401) {
            forget(accessToken);
        }
        boolean temporary = answer.status() == 401 || answer.status() == 429 || answer.status() >= 500;
        log.warn("FCM refused a message with HTTP {} ({})", answer.status(), errorCode);
        throw new DeliveryException("FCM answered HTTP " + answer.status() + (errorCode == null ? "" : " " + errorCode),
                !temporary);
    }

    private String errorCode(byte[] body) {
        try {
            JsonNode error = objectMapper.readTree(body).path("error");
            for (JsonNode detail : error.path("details")) {
                if (detail.hasNonNull("errorCode")) {
                    return detail.get("errorCode").asText();
                }
            }
            return error.hasNonNull("status") ? error.get("status").asText() : null;
        } catch (IOException ex) {
            return null;
        }
    }

    private AccessToken accessToken() {
        AccessToken current = cachedToken;
        if (current != null && clock.instant().isBefore(current.renewAt())) {
            return current;
        }
        tokenLock.lock();
        try {
            current = cachedToken;
            if (current == null || !clock.instant().isBefore(current.renewAt())) {
                current = fetchAccessToken();
                cachedToken = current;
            }
            return current;
        } finally {
            tokenLock.unlock();
        }
    }

    private AccessToken fetchAccessToken() {
        Instant now = clock.instant();
        String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
                + "&assertion=" + URLEncoder.encode(account.assertion(SCOPE, now), StandardCharsets.UTF_8);
        Answer answer = exchange(() -> http.post().uri(URI.create(account.tokenUri()))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .exchange((request, response) -> new Answer(response.getStatusCode().value(),
                        response.getBody().readAllBytes())));
        if (answer.status() / 100 != 2) {
            log.error("Google refused the Firebase service account (HTTP {})", answer.status());
            throw new DeliveryException("Google sign-in for FCM failed with HTTP " + answer.status(), false);
        }
        try {
            JsonNode json = objectMapper.readTree(answer.body());
            Duration lifetime = Duration.ofSeconds(json.path("expires_in").asLong(3600));
            return new AccessToken(json.path("access_token").asText(), now.plus(lifetime).minus(RENEW_BEFORE_EXPIRY));
        } catch (IOException ex) {
            throw new DeliveryException("Google answered with an unreadable token", false, ex);
        }
    }

    private void forget(AccessToken token) {
        tokenLock.lock();
        try {
            if (cachedToken == token) {
                cachedToken = null;
            }
        } finally {
            tokenLock.unlock();
        }
    }

    private static Answer exchange(java.util.function.Supplier<Answer> call) {
        try {
            return call.get();
        } catch (RestClientException ex) {
            throw new DeliveryException("FCM could not be reached: " + ex.getClass().getSimpleName(), false, ex);
        }
    }

    private record Answer(int status, byte[] body) {
    }

    private record AccessToken(String value, Instant renewAt) {
    }
}
