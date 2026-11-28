-- Phase 1: infrastructure tables only.
-- Conventions for every table: InnoDB, utf8mb4 / utf8mb4_0900_ai_ci, BIGINT surrogate key,
-- CHAR(36) public_id, UTC DATETIME(6) audit columns, BIGINT optimistic-lock version.

CREATE TABLE idempotency_keys
(
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    public_id          CHAR(36)     NOT NULL,
    scope              VARCHAR(64)  NOT NULL COMMENT 'Operation the key protects, e.g. ORDER_CREATE',
    owner_reference    VARCHAR(64)  NOT NULL COMMENT 'Public id of the caller that sent the key',
    idempotency_key    VARCHAR(128) NOT NULL,
    request_hash       CHAR(64)     NOT NULL COMMENT 'SHA-256 hex of the canonical request body',
    status             VARCHAR(16)  NOT NULL,
    response_status    INT          NULL,
    response_body      JSON         NULL,
    resource_public_id CHAR(36)     NULL,
    expires_at         DATETIME(6)  NOT NULL,
    created_at         DATETIME(6)  NOT NULL,
    updated_at         DATETIME(6)  NOT NULL,
    created_by         VARCHAR(64)  NULL,
    updated_by         VARCHAR(64)  NULL,
    version            BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_idempotency_keys_public_id UNIQUE (public_id),
    CONSTRAINT uk_idempotency_keys_scope_owner_key UNIQUE (scope, owner_reference, idempotency_key),
    CONSTRAINT ck_idempotency_keys_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'FAILED')),
    INDEX idx_idempotency_keys_expires_at (expires_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Stored Idempotency-Key headers for order and payment POST endpoints';
