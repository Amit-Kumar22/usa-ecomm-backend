-- Phase 19: gift cards. Staff issue them; customers buy them with PayPal when switched on. Redeeming a card moves
-- its value to the customer's store credit. Codes are stored only as SHA-256 hashes.

CREATE TABLE gift_card_settings
(
    id                BIGINT       NOT NULL,
    purchase_enabled  BOOLEAN      NOT NULL,
    min_amount_minor  BIGINT       NOT NULL,
    max_amount_minor  BIGINT       NOT NULL,
    preset_amounts    VARCHAR(100) NOT NULL COMMENT 'Comma-separated USD amounts shown as buttons',
    validity_days     INT          NULL COMMENT 'NULL = cards never expire',
    updated_at        DATETIME(6)  NOT NULL,
    updated_by        VARCHAR(64)  NULL,
    version           BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT ck_gift_card_settings_single CHECK (id = 1),
    CONSTRAINT ck_gift_card_settings_values CHECK (min_amount_minor >= 100 AND max_amount_minor >= min_amount_minor
        AND max_amount_minor <= 100000000 AND (validity_days IS NULL OR validity_days >= 1))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO gift_card_settings (id, purchase_enabled, min_amount_minor, max_amount_minor, preset_amounts,
                                validity_days, updated_at)
VALUES (1, FALSE, 1000, 50000, '25,50,100', NULL, NOW(6));

CREATE TABLE gift_card_purchases
(
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    public_id         CHAR(36)      NOT NULL,
    buyer_user_id     BIGINT        NOT NULL,
    amount_minor      BIGINT        NOT NULL,
    currency          CHAR(3)       NOT NULL,
    recipient_email   VARCHAR(254)  NOT NULL,
    recipient_name    VARCHAR(80)   NULL,
    sender_name       VARCHAR(80)   NULL,
    message           VARCHAR(500)  NULL,
    status            VARCHAR(16)   NOT NULL,
    paypal_order_id   VARCHAR(64)   NULL,
    paypal_capture_id VARCHAR(64)   NULL,
    paid_at           DATETIME(6)   NULL,
    refunded_at       DATETIME(6)   NULL,
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    created_by        VARCHAR(64)   NULL,
    updated_by        VARCHAR(64)   NULL,
    version           BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_gift_card_purchases_public_id UNIQUE (public_id),
    CONSTRAINT uk_gift_card_purchases_paypal_order UNIQUE (paypal_order_id),
    CONSTRAINT uk_gift_card_purchases_capture UNIQUE (paypal_capture_id),
    CONSTRAINT fk_gift_card_purchases_buyer FOREIGN KEY (buyer_user_id) REFERENCES users (id),
    CONSTRAINT ck_gift_card_purchases_status CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'REFUNDED')),
    CONSTRAINT ck_gift_card_purchases_amount CHECK (amount_minor > 0 AND currency = 'USD'),
    INDEX idx_gift_card_purchases_buyer (buyer_user_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE gift_cards
(
    id                   BIGINT       NOT NULL AUTO_INCREMENT,
    public_id            CHAR(36)     NOT NULL,
    code_hash            CHAR(64)     NOT NULL,
    code_last4           CHAR(4)      NOT NULL,
    amount_minor         BIGINT       NOT NULL,
    currency             CHAR(3)      NOT NULL,
    status               VARCHAR(16)  NOT NULL,
    source               VARCHAR(16)  NOT NULL,
    purchase_id          BIGINT       NULL,
    expires_at           DATETIME(6)  NULL,
    recipient_email      VARCHAR(254) NULL,
    recipient_name       VARCHAR(80)  NULL,
    sender_name          VARCHAR(80)  NULL,
    message              VARCHAR(500) NULL,
    note                 VARCHAR(300) NULL COMMENT 'Staff only',
    redeemed_by_user_id  BIGINT       NULL,
    redeemed_at          DATETIME(6)  NULL,
    disabled_reason      VARCHAR(300) NULL,
    created_at           DATETIME(6)  NOT NULL,
    updated_at           DATETIME(6)  NOT NULL,
    created_by           VARCHAR(64)  NULL,
    updated_by           VARCHAR(64)  NULL,
    version              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_gift_cards_public_id UNIQUE (public_id),
    CONSTRAINT uk_gift_cards_code UNIQUE (code_hash),
    CONSTRAINT uk_gift_cards_purchase UNIQUE (purchase_id),
    CONSTRAINT fk_gift_cards_purchase FOREIGN KEY (purchase_id) REFERENCES gift_card_purchases (id),
    CONSTRAINT fk_gift_cards_redeemer FOREIGN KEY (redeemed_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_gift_cards_status CHECK (status IN ('ACTIVE', 'REDEEMED', 'DISABLED')),
    CONSTRAINT ck_gift_cards_source CHECK (source IN ('ADMIN', 'PURCHASE')),
    CONSTRAINT ck_gift_cards_amount CHECK (amount_minor > 0 AND currency = 'USD'),
    INDEX idx_gift_cards_status (status, created_at),
    INDEX idx_gift_cards_recipient (recipient_email)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
