package com.biharibazaar.api.common.idempotency;

import com.biharibazaar.api.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;

/**
 * A client-supplied {@code Idempotency-Key} together with a fingerprint of the request it was first
 * used with and, once processed, the response to replay. Keys are unique per {@code scope}
 * (e.g. {@code ORDER_CREATE}) and per {@code ownerReference} (the caller's public id), so two
 * customers can never collide.
 */
@Getter
@Entity
@Table(name = "idempotency_keys")
public class IdempotencyRecord extends BaseEntity {

    @Column(name = "scope", nullable = false, length = 64, updatable = false)
    private String scope;

    @Column(name = "owner_reference", nullable = false, length = 64, updatable = false)
    private String ownerReference;

    @Column(name = "idempotency_key", nullable = false, length = 128, updatable = false)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_hash", nullable = false, length = 64, updatable = false)
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 16)
    private IdempotencyStatus status;

    @Column(name = "response_status")
    private Integer responseStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_body")
    private String responseBody;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "resource_public_id", length = 36)
    private String resourcePublicId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected IdempotencyRecord() {
        // Required by JPA.
    }

    private IdempotencyRecord(String scope, String ownerReference, String idempotencyKey,
                              String requestHash, Instant expiresAt) {
        this.scope = Objects.requireNonNull(scope);
        this.ownerReference = Objects.requireNonNull(ownerReference);
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
        this.requestHash = Objects.requireNonNull(requestHash);
        this.expiresAt = Objects.requireNonNull(expiresAt);
        this.status = IdempotencyStatus.IN_PROGRESS;
    }

    public static IdempotencyRecord start(String scope, String ownerReference, String idempotencyKey,
                                          String requestHash, Instant expiresAt) {
        return new IdempotencyRecord(scope, ownerReference, idempotencyKey, requestHash, expiresAt);
    }

    public void complete(int httpStatus, String responseJson, String createdResourcePublicId) {
        this.status = IdempotencyStatus.COMPLETED;
        this.responseStatus = httpStatus;
        this.responseBody = responseJson;
        this.resourcePublicId = createdResourcePublicId;
    }

    public void fail() {
        this.status = IdempotencyStatus.FAILED;
    }

    public boolean matchesRequest(String otherRequestHash) {
        return requestHash.equals(otherRequestHash);
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }
}
