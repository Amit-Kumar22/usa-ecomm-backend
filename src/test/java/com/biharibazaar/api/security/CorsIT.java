package com.biharibazaar.api.security;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.net.URI;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Browsers hide any response without CORS headers, so error responses need them as much as successful ones.
 */
@TestPropertySource(properties = "app.rate-limit.enabled=true")
class CorsIT extends AbstractIntegrationTest {

    private static final String ORIGIN = "http://localhost:3000";

    @Test
    void errorResponsesCarryExactlyOneCorsHeader() {
        assertAllowed(api.exchange(HttpMethod.GET, "/api/v1/me", null, null, Map.of("Origin", ORIGIN)).entity(), 401);

        HttpHeaders headers = new HttpHeaders();
        headers.setOrigin(ORIGIN);
        headers.setContentType(MediaType.APPLICATION_JSON);
        assertAllowed(restTemplate.exchange(URI.create(restTemplate.getRootUri() + "//api/v1/auth/login"),
                HttpMethod.POST, new HttpEntity<>("{}", headers), String.class), 400);
    }

    @Test
    void rateLimitedResponseCarriesCorsHeadersAndRetryAfter() {
        ApiClient.Response response = null;
        for (int i = 0; i < 11; i++) {
            response = api.exchange(HttpMethod.POST, "/api/v1/auth/login", Map.of(), null, Map.of("Origin", ORIGIN));
        }
        assertAllowed(response.entity(), 429);
        assertThat(response.header(HttpHeaders.RETRY_AFTER)).isNotBlank();
        assertThat(response.entity().getHeaders().getAccessControlExposeHeaders()).contains(HttpHeaders.RETRY_AFTER);
    }

    @Test
    void preflightAllowsOurHeadersAndOnlyConfiguredOrigins() {
        for (String header : List.of("authorization", "content-type", "idempotency-key", "x-cart-token")) {
            assertAllowed(preflight(ORIGIN, header), 200);
        }
        ResponseEntity<String> unknown = preflight("http://localhost:5173", "authorization");
        assertThat(unknown.getStatusCode().value()).isEqualTo(403);
        assertThat(unknown.getHeaders().getAccessControlAllowOrigin()).isNull();
    }

    private ResponseEntity<String> preflight(String origin, String header) {
        // Not ApiClient: a refused preflight has a plain-text body.
        HttpHeaders headers = new HttpHeaders();
        headers.setOrigin(origin);
        headers.setAccessControlRequestMethod(HttpMethod.POST);
        headers.setAccessControlRequestHeaders(List.of(header));
        return restTemplate.exchange("/api/v1/orders", HttpMethod.OPTIONS, new HttpEntity<>(headers), String.class);
    }

    private static void assertAllowed(ResponseEntity<String> response, int status) {
        assertThat(response.getStatusCode().value()).as(response.getBody()).isEqualTo(status);
        assertThat(response.getHeaders().get(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).containsExactly(ORIGIN);
    }
}
