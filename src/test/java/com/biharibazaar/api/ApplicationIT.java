package com.biharibazaar.api;

import com.biharibazaar.api.common.idempotency.IdempotencyRecord;
import com.biharibazaar.api.common.idempotency.IdempotencyRecordRepository;
import com.biharibazaar.api.common.idempotency.IdempotencyStatus;
import com.biharibazaar.api.security.SecurityAuditorAware;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApplicationIT extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private Flyway flyway;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Test
    void contextLoadsAndAppliesMigrations() {
        assertThat(flyway.info().current()).isNotNull();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("10");
    }

    @Test
    void healthIsPublicAndReportsDatabase() throws Exception {
        ResponseEntity<String> response = restTemplate.getForEntity("/actuator/health", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = objectMapper.readTree(response.getBody());
        assertThat(body.path("status").asText()).isEqualTo("UP");
        assertThat(body.path("components").path("db").path("status").asText()).isEqualTo("UP");
        assertThat(body.path("components").path("db").has("details")).isFalse();
    }

    @Test
    void livenessAndReadinessProbesArePublic() {
        assertThat(restTemplate.getForEntity("/actuator/health/liveness", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.getForEntity("/actuator/health/readiness", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void otherActuatorEndpointsRequireAuthentication() throws Exception {
        ResponseEntity<String> response = restTemplate.getForEntity("/actuator/info", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(objectMapper.readTree(response.getBody()).path("errorCode").asText())
                .isEqualTo("AUTHENTICATION_REQUIRED");
    }

    @Test
    void unknownApiRoutesAreDeniedWithProblemDetailAndTraceId() throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Request-Id", "it-trace-12345");

        ResponseEntity<String> response = restTemplate.exchange(
                "/api/v1/anything", HttpMethod.GET, new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getHeaders().getFirst("X-Request-Id")).isEqualTo("it-trace-12345");
        JsonNode body = objectMapper.readTree(response.getBody());
        assertThat(body.path("status").asInt()).isEqualTo(401);
        assertThat(body.path("traceId").asText()).isEqualTo("it-trace-12345");
        assertThat(body.path("instance").asText()).isEqualTo("/api/v1/anything");
        assertThat(body.path("type").asText()).isEqualTo("urn:problem-type:authentication-required");
        assertThat(body.hasNonNull("timestamp")).isTrue();
    }

    @Test
    void apiDocsRequireAdminWhenNotPublic() throws Exception {
        ResponseEntity<String> config = restTemplate.getForEntity("/v3/api-docs/swagger-config", String.class);

        assertThat(config.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void baseEntityAuditingAndConstraintsWorkAgainstMysql() {
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MICROS);
        String key = UUID.randomUUID().toString();
        IdempotencyRecord saved = idempotencyRecordRepository.saveAndFlush(
                IdempotencyRecord.start("ORDER_CREATE", "customer-1", key, "a".repeat(64), expiresAt));

        IdempotencyRecord loaded = idempotencyRecordRepository
                .findByScopeAndOwnerReferenceAndIdempotencyKey("ORDER_CREATE", "customer-1", key)
                .orElseThrow();
        assertThat(loaded.getId()).isNotNull();
        assertThat(loaded.getPublicId()).isEqualTo(saved.getPublicId()).hasSize(36);
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(loaded.getUpdatedAt()).isNotNull();
        assertThat(loaded.getCreatedBy()).isEqualTo(SecurityAuditorAware.SYSTEM_AUDITOR);
        assertThat(loaded.getVersion()).isZero();
        assertThat(loaded.getStatus()).isEqualTo(IdempotencyStatus.IN_PROGRESS);
        assertThat(loaded.getExpiresAt()).isEqualTo(expiresAt);

        assertThatThrownBy(() -> idempotencyRecordRepository.saveAndFlush(
                IdempotencyRecord.start("ORDER_CREATE", "customer-1", key, "b".repeat(64), expiresAt)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void doubleSlashUrlIsAClear400() throws Exception {
        ResponseEntity<String> response = restTemplate.exchange(java.net.URI.create(
                restTemplate.getRootUri() + "//api/v1/auth/login"), HttpMethod.POST, new HttpEntity<>("{}", jsonHeaders()),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        JsonNode body = objectMapper.readTree(response.getBody());
        assertThat(body.path("errorCode").asText()).isEqualTo("MALFORMED_REQUEST");
        assertThat(body.path("detail").asText()).contains("double slashes");
    }

    private static HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
}
