-- Phase 6: PayPal payments, refunds, webhook events and the transactional outbox.

-- ---------------------------------------------------------------------------------------------
-- Orders: payment states. While capture_token is set, a capture is running or its result is
-- unknown: the stock stays held and the order cannot expire.
-- ---------------------------------------------------------------------------------------------
ALTER TABLE orders
    DROP CHECK ck_orders_status,
    ADD COLUMN capture_token      CHAR(36)    NULL AFTER payment_expires_at,
    ADD COLUMN capture_started_at DATETIME(6) NULL AFTER capture_token,
    ADD COLUMN paid_at            DATETIME(6) NULL AFTER capture_started_at,
    ADD COLUMN review_reason      VARCHAR(32) NULL COMMENT 'Why an admin must look at this order',
    ADD COLUMN review_flagged_at  DATETIME(6) NULL;

ALTER TABLE orders
    ADD CONSTRAINT ck_orders_status CHECK (status IN
        ('PENDING_PAYMENT', 'PAYMENT_PENDING_REVIEW', 'PAID', 'ON_HOLD', 'PARTIALLY_REFUNDED', 'REFUNDED', 'EXPIRED')),
    ADD CONSTRAINT ck_orders_capture CHECK ((capture_token IS NULL) = (capture_started_at IS NULL)),
    ADD INDEX idx_orders_review (review_flagged_at);

-- ---------------------------------------------------------------------------------------------
-- One row per attempt to pay. Card data never reaches us.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE payments
(
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    public_id             CHAR(36)      NOT NULL,
    order_id              BIGINT        NOT NULL,
    gateway               VARCHAR(16)   NOT NULL,
    platform              VARCHAR(16)   NOT NULL,
    idempotency_key       VARCHAR(128)  NOT NULL,
    paypal_order_id       VARCHAR(64)   NULL COMMENT 'NULL until PayPal has confirmed creation',
    paypal_capture_id     VARCHAR(64)   NULL,
    payer_id              VARCHAR(64)   NULL,
    payer_email           VARCHAR(254)  NULL COMMENT 'Personal data; never logged',
    amount_minor          BIGINT        NOT NULL,
    currency              CHAR(3)       NOT NULL,
    captured_amount_minor BIGINT        NULL COMMENT 'What PayPal actually captured',
    captured_currency     CHAR(3)       NULL,
    refunded_amount_minor BIGINT        NOT NULL DEFAULT 0 COMMENT 'Completed refunds, in the captured currency',
    status                VARCHAR(24)   NOT NULL,
    failure_reason        VARCHAR(128)  NULL,
    approve_url           VARCHAR(2048) NULL,
    settles_order         BOOLEAN       NOT NULL DEFAULT FALSE COMMENT 'FALSE for duplicate payments',
    captured_at           DATETIME(6)   NULL,
    reversed_at           DATETIME(6)   NULL COMMENT 'Chargeback or reversal',
    created_at            DATETIME(6)   NOT NULL,
    updated_at            DATETIME(6)   NOT NULL,
    created_by            VARCHAR(64)   NULL,
    updated_by            VARCHAR(64)   NULL,
    version               BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_payments_public_id UNIQUE (public_id),
    CONSTRAINT uk_payments_paypal_order UNIQUE (paypal_order_id),
    CONSTRAINT uk_payments_paypal_capture UNIQUE (paypal_capture_id),
    CONSTRAINT uk_payments_idempotency UNIQUE (order_id, idempotency_key),
    CONSTRAINT fk_payments_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT ck_payments_gateway CHECK (gateway IN ('PAYPAL')),
    CONSTRAINT ck_payments_platform CHECK (platform IN ('WEB', 'ANDROID')),
    CONSTRAINT ck_payments_status CHECK (status IN ('CREATED', 'APPROVED', 'CAPTURED', 'PENDING', 'FAILED', 'CANCELLED',
                                                    'REFUNDED', 'PARTIALLY_REFUNDED')),
    CONSTRAINT ck_payments_amounts CHECK (amount_minor > 0 AND refunded_amount_minor >= 0
        AND refunded_amount_minor <= COALESCE(captured_amount_minor, 0)),
    CONSTRAINT ck_payments_captured CHECK ((captured_at IS NULL) = (captured_amount_minor IS NULL)
        AND (captured_at IS NULL) = (captured_currency IS NULL)),
    INDEX idx_payments_status (status, id),
    INDEX idx_payments_created (created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE refunds
(
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    public_id        CHAR(36)     NOT NULL,
    order_id         BIGINT       NOT NULL,
    payment_id       BIGINT       NOT NULL,
    idempotency_key  VARCHAR(128) NULL COMMENT 'NULL for refunds made in the PayPal dashboard',
    request_hash     CHAR(64)     NULL,
    paypal_refund_id VARCHAR(64)  NULL COMMENT 'NULL until PayPal has confirmed the refund',
    amount_minor     BIGINT       NOT NULL,
    currency         CHAR(3)      NOT NULL,
    reason           VARCHAR(255) NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    failure_reason   VARCHAR(128) NULL,
    requested_by     VARCHAR(64)  NOT NULL,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    created_by       VARCHAR(64)  NULL,
    updated_by       VARCHAR(64)  NULL,
    version          BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_refunds_public_id UNIQUE (public_id),
    CONSTRAINT uk_refunds_paypal_refund UNIQUE (paypal_refund_id),
    CONSTRAINT uk_refunds_idempotency UNIQUE (order_id, idempotency_key),
    CONSTRAINT fk_refunds_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_refunds_payment FOREIGN KEY (payment_id) REFERENCES payments (id),
    CONSTRAINT ck_refunds_amount CHECK (amount_minor > 0),
    CONSTRAINT ck_refunds_status CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED', 'CANCELLED')),
    INDEX idx_refunds_status (status, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Verified webhook events, stored before they are processed. The payload is the exact text received.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE payment_events
(
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    public_id        CHAR(36)     NOT NULL,
    paypal_event_id  VARCHAR(64)  NOT NULL,
    event_type       VARCHAR(64)  NOT NULL,
    resource_id      VARCHAR(64)  NULL,
    payload          MEDIUMTEXT   NOT NULL,
    received_at      DATETIME(6)  NOT NULL,
    processed_at     DATETIME(6)  NULL,
    attempts         INT          NOT NULL DEFAULT 0,
    next_attempt_at  DATETIME(6)  NULL COMMENT 'NULL once processed or given up',
    processing_error VARCHAR(500) NULL,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    created_by       VARCHAR(64)  NULL,
    updated_by       VARCHAR(64)  NULL,
    version          BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_payment_events_public_id UNIQUE (public_id),
    CONSTRAINT uk_payment_events_paypal_event UNIQUE (paypal_event_id),
    INDEX idx_payment_events_due (next_attempt_at),
    INDEX idx_payment_events_resource (resource_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Outbox: events saved in the same transaction as the change they describe, then delivered at
-- least once by a job.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE outbox_events
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    event_type      VARCHAR(64)  NOT NULL,
    aggregate_id    VARCHAR(64)  NOT NULL,
    payload         TEXT         NOT NULL,
    published_at    DATETIME(6)  NULL,
    attempts        INT          NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6)  NULL COMMENT 'NULL once published',
    last_error      VARCHAR(500) NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_outbox_events_public_id UNIQUE (public_id),
    INDEX idx_outbox_events_due (next_attempt_at, id),
    INDEX idx_outbox_events_aggregate (aggregate_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
