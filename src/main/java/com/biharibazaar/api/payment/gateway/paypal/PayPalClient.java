package com.biharibazaar.api.payment.gateway.paypal;

import com.biharibazaar.api.payment.config.PaymentProperties;
import com.biharibazaar.api.payment.gateway.PaymentGatewayException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Authenticated JSON calls to PayPal. The access token is shared and renewed shortly before it expires.
 * Network errors and 5xx answers are tried again with growing delays; 4xx answers never are. Logs contain
 * only PayPal paths, status codes, error names and debug ids.
 */
@Slf4j
class PayPalClient {

    private static final Duration RENEW_BEFORE_EXPIRY = Duration.ofSeconds(60);
    private static final Set<String> NOT_APPROVED = Set.of("ORDER_NOT_APPROVED", "PAYER_ACTION_REQUIRED");
    private static final Set<String> DECLINED = Set.of("INSTRUMENT_DECLINED", "PAYER_CANNOT_PAY", "TRANSACTION_REFUSED",
            "PAYER_ACCOUNT_RESTRICTED", "PAYER_ACCOUNT_LOCKED_OR_CLOSED", "CARD_EXPIRED");

    private final RestClient http;
    private final PaymentProperties.PayPal properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final ReentrantLock tokenLock = new ReentrantLock();
    private volatile AccessToken cachedToken;

    /**
     * @param http configured with the base URL and timeouts
     */
    PayPalClient(RestClient http, PaymentProperties.PayPal properties, ObjectMapper objectMapper, Clock clock) {
        this.http = http;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    <T> T get(Class<T> type, String path, Object... pathVariables) {
        return call(HttpMethod.GET, null, null, type, path, pathVariables);
    }

    /**
     * @param requestId sent as PayPal-Request-Id and kept the same for every retry; may be null
     */
    <T> T post(Object body, String requestId, Class<T> type, String path, Object... pathVariables) {
        return call(HttpMethod.POST, write(body), requestId, type, path, pathVariables);
    }

    /**
     * Sends JSON text exactly as given.
     */
    <T> T postRaw(String json, Class<T> type, String path) {
        return call(HttpMethod.POST, json.getBytes(StandardCharsets.UTF_8), null, type, path);
    }

    private <T> T call(HttpMethod method, byte[] body, String requestId, Class<T> type, String path, Object... variables) {
        AccessToken token = token();
        Answer answer = send(path, () -> {
            RestClient.RequestBodySpec request = http.method(method).uri(path, variables)
                    .accept(MediaType.APPLICATION_JSON)
                    .header("Prefer", "return=representation")
                    .headers(headers -> {
                        headers.setBearerAuth(token.value());
                        if (requestId != null) {
                            headers.set("PayPal-Request-Id", requestId);
                        }
                    });
            if (body != null) {
                request.contentType(MediaType.APPLICATION_JSON).body(body);
            } else if (method == HttpMethod.POST) {
                request.contentType(MediaType.APPLICATION_JSON);
            }
            return request.exchange((sent, response) ->
                    new Answer(response.getStatusCode().value(), response.getBody().readAllBytes()));
        });
        if (answer.status() == 401) {
            forget(token);
        }
        return read(answer, type, path);
    }

    private AccessToken token() {
        AccessToken current = cachedToken;
        if (current != null && clock.instant().isBefore(current.renewAt())) {
            return current;
        }
        tokenLock.lock();
        try {
            current = cachedToken;
            if (current == null || !clock.instant().isBefore(current.renewAt())) {
                current = fetchToken();
                cachedToken = current;
            }
            return current;
        } finally {
            tokenLock.unlock();
        }
    }

    private AccessToken fetchToken() {
        String path = "/v1/oauth2/token";
        Instant requestedAt = clock.instant();
        Answer answer = send(path, () -> http.post().uri(path)
                .headers(headers -> headers.setBasicAuth(properties.clientId(), properties.clientSecret(), StandardCharsets.UTF_8))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .accept(MediaType.APPLICATION_JSON)
                .body("grant_type=client_credentials")
                .exchange((sent, response) ->
                        new Answer(response.getStatusCode().value(), response.getBody().readAllBytes())));
        if (answer.status() / 100 != 2) {
            log.error("PayPal refused the API credentials for {} (HTTP {})", properties.mode(), answer.status());
            throw new PaymentGatewayException(PaymentGatewayException.Kind.UNAVAILABLE, "AUTHENTICATION_FAILURE",
                    "PayPal sign-in failed with HTTP " + answer.status());
        }
        PayPalMessages.TokenResponse token = read(answer, PayPalMessages.TokenResponse.class, path);
        Duration lifetime = Duration.ofSeconds(token.expiresIn());
        Duration margin = RENEW_BEFORE_EXPIRY.compareTo(lifetime.dividedBy(2)) < 0 ? RENEW_BEFORE_EXPIRY : lifetime.dividedBy(2);
        return new AccessToken(token.accessToken(), requestedAt.plus(lifetime).minus(margin));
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

    private Answer send(String path, Supplier<Answer> request) {
        for (int attempt = 1; ; attempt++) {
            boolean last = attempt >= properties.maxAttempts();
            try {
                Answer answer = request.get();
                if (answer.status() < 500 || last) {
                    return answer;
                }
                log.warn("PayPal {} answered HTTP {} (attempt {} of {})", path, answer.status(), attempt, properties.maxAttempts());
            } catch (ResourceAccessException ex) {
                if (last) {
                    throw new PaymentGatewayException(PaymentGatewayException.Kind.UNAVAILABLE, "NETWORK_ERROR",
                            "No answer from PayPal for " + path, ex);
                }
                log.warn("No answer from PayPal for {} (attempt {} of {})", path, attempt, properties.maxAttempts());
            }
            pause(attempt);
        }
    }

    private void pause(int attempt) {
        long base = properties.retryBackoff().toMillis() << (attempt - 1);
        try {
            Thread.sleep(base + ThreadLocalRandom.current().nextLong(base / 2 + 1));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new PaymentGatewayException(PaymentGatewayException.Kind.UNAVAILABLE, "INTERRUPTED",
                    "Interrupted while waiting for PayPal", ex);
        }
    }

    private <T> T read(Answer answer, Class<T> type, String path) {
        if (answer.status() / 100 != 2) {
            throw failure(answer, path);
        }
        try {
            T value = objectMapper.readValue(answer.body(), type);
            if (value != null) {
                return value;
            }
        } catch (IOException ex) {
            log.error("PayPal {} answered HTTP {} with a body that could not be read", path, answer.status());
        }
        // The request was accepted, so its result is unknown rather than refused.
        throw new PaymentGatewayException(PaymentGatewayException.Kind.UNAVAILABLE, "UNREADABLE_RESPONSE",
                "Unreadable answer from PayPal for " + path);
    }

    private PaymentGatewayException failure(Answer answer, String path) {
        PayPalMessages.ErrorResponse error = null;
        try {
            error = objectMapper.readValue(answer.body(), PayPalMessages.ErrorResponse.class);
        } catch (IOException ex) {
            log.debug("PayPal {} sent an error without a JSON body", path);
        }
        String issue = "HTTP_" + answer.status();
        String debugId = null;
        if (error != null) {
            debugId = error.debugId();
            if (error.details() != null && !error.details().isEmpty() && error.details().getFirst().issue() != null) {
                issue = error.details().getFirst().issue();
            } else if (error.name() != null || error.error() != null) {
                issue = error.name() != null ? error.name() : error.error();
            }
        }
        PaymentGatewayException.Kind kind = kind(answer.status(), issue);
        String message = "PayPal " + path + " answered HTTP " + answer.status() + " " + issue + " (debug id " + debugId + ")";
        log.warn("{}: {}", kind, message);
        return new PaymentGatewayException(kind, issue, message);
    }

    /**
     * Only 400 and 422 are clear refusals. Others, such as 401, 409 and 429, say nothing about an earlier try
     * of the same request.
     */
    private static PaymentGatewayException.Kind kind(int status, String issue) {
        if (status == 404) {
            return PaymentGatewayException.Kind.NOT_FOUND;
        }
        if (status != 400 && status != 422) {
            return PaymentGatewayException.Kind.UNAVAILABLE;
        }
        if (NOT_APPROVED.contains(issue)) {
            return PaymentGatewayException.Kind.NOT_APPROVED;
        }
        return DECLINED.contains(issue) ? PaymentGatewayException.Kind.DECLINED : PaymentGatewayException.Kind.REJECTED;
    }

    private byte[] write(Object body) {
        try {
            return body == null ? null : objectMapper.writeValueAsBytes(body);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not write the PayPal request", ex);
        }
    }

    private record Answer(int status, byte[] body) {
    }

    private record AccessToken(String value, Instant renewAt) {

        /** Leaves out the token. */
        @Override
        public String toString() {
            return "AccessToken[renewAt=" + renewAt + "]";
        }
    }
}
