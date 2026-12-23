-- Phase 21: returns. Customers ask to send delivered items back; staff approve, give a return label, receive the
-- parcel and refund to PayPal or store credit. Every rule is a setting and returns start switched off.

CREATE TABLE return_settings
(
    id                            BIGINT        NOT NULL,
    enabled                       BOOLEAN       NOT NULL,
    window_days                   INT           NOT NULL COMMENT 'Days after delivery to ask for a return',
    apparel_returnable            BOOLEAN       NOT NULL,
    food_returnable               BOOLEAN       NOT NULL,
    customer_pays_return_shipping BOOLEAN       NOT NULL,
    return_shipping_fee_minor     BIGINT        NOT NULL COMMENT 'Taken off the refund when the customer pays',
    restocking_fee_percent        DECIMAL(5, 2) NOT NULL,
    store_credit_allowed          BOOLEAN       NOT NULL,
    instructions                  VARCHAR(2000) NULL COMMENT 'Shown to customers, e.g. how to pack',
    updated_at                    DATETIME(6)   NOT NULL,
    updated_by                    VARCHAR(64)   NULL,
    version                       BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT ck_return_settings_single CHECK (id = 1),
    CONSTRAINT ck_return_settings_values CHECK (window_days BETWEEN 1 AND 365 AND return_shipping_fee_minor >= 0
        AND restocking_fee_percent BETWEEN 0 AND 100)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO return_settings (id, enabled, window_days, apparel_returnable, food_returnable,
                             customer_pays_return_shipping, return_shipping_fee_minor, restocking_fee_percent,
                             store_credit_allowed, instructions, updated_at)
VALUES (1, FALSE, 14, TRUE, FALSE, TRUE, 0, 0, TRUE, NULL, NOW(6));

CREATE TABLE return_requests
(
    id                   BIGINT        NOT NULL AUTO_INCREMENT,
    public_id            CHAR(36)      NOT NULL,
    order_id             BIGINT        NOT NULL,
    user_id              BIGINT        NOT NULL,
    status               VARCHAR(16)   NOT NULL,
    reason               VARCHAR(24)   NOT NULL,
    comment              VARCHAR(1000) NULL,
    refund_method        VARCHAR(16)   NOT NULL,
    currency             CHAR(3)       NOT NULL,
    items_value_minor    BIGINT        NOT NULL COMMENT 'Goods after discounts, plus their share of sales tax',
    restocking_fee_minor BIGINT        NOT NULL,
    shipping_fee_minor   BIGINT        NOT NULL,
    refund_amount_minor  BIGINT        NULL COMMENT 'What was refunded',
    staff_note           VARCHAR(1000) NULL,
    label_file_key       VARCHAR(200)  NULL,
    label_content_type   VARCHAR(64)   NULL,
    return_carrier       VARCHAR(60)   NULL,
    return_tracking      VARCHAR(80)   NULL,
    customer_shipped_at  DATETIME(6)   NULL,
    decided_by           VARCHAR(64)   NULL,
    approved_at          DATETIME(6)   NULL,
    received_at          DATETIME(6)   NULL,
    refunded_at          DATETIME(6)   NULL,
    refund_id            BIGINT        NULL,
    created_at           DATETIME(6)   NOT NULL,
    updated_at           DATETIME(6)   NOT NULL,
    created_by           VARCHAR(64)   NULL,
    updated_by           VARCHAR(64)   NULL,
    version              BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_return_requests_public_id UNIQUE (public_id),
    CONSTRAINT fk_return_requests_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_return_requests_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_return_requests_status CHECK (status IN ('REQUESTED', 'APPROVED', 'SHIPPED_BACK', 'RECEIVED',
                                                           'REFUNDED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_return_requests_reason CHECK (reason IN ('CHANGED_MIND', 'DOES_NOT_FIT', 'NOT_AS_DESCRIBED',
                                                           'QUALITY', 'OTHER')),
    CONSTRAINT ck_return_requests_method CHECK (refund_method IN ('ORIGINAL', 'STORE_CREDIT')),
    INDEX idx_return_requests_order (order_id),
    INDEX idx_return_requests_user (user_id, id),
    INDEX idx_return_requests_status (status, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE return_request_items
(
    id            BIGINT NOT NULL AUTO_INCREMENT,
    return_id     BIGINT NOT NULL,
    order_item_id BIGINT NOT NULL,
    quantity      INT    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_return_request_items_return FOREIGN KEY (return_id) REFERENCES return_requests (id),
    CONSTRAINT fk_return_request_items_item FOREIGN KEY (order_item_id) REFERENCES order_items (id),
    CONSTRAINT uk_return_request_items UNIQUE (return_id, order_item_id),
    CONSTRAINT ck_return_request_items_quantity CHECK (quantity > 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
