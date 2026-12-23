-- Phase 17: "tell me when the price drops".

CREATE TABLE price_alerts
(
    id                    BIGINT      NOT NULL AUTO_INCREMENT,
    public_id             CHAR(36)    NOT NULL,
    user_id               BIGINT      NOT NULL,
    variant_id            BIGINT      NOT NULL,
    reference_price_minor BIGINT      NOT NULL COMMENT 'Price when the customer subscribed',
    target_price_minor    BIGINT      NULL COMMENT 'Notify at or below this; NULL means any drop',
    status                VARCHAR(16) NOT NULL,
    notified_at           DATETIME(6) NULL,
    notified_price_minor  BIGINT      NULL,
    created_at            DATETIME(6) NOT NULL,
    updated_at            DATETIME(6) NOT NULL,
    created_by            VARCHAR(64) NULL,
    updated_by            VARCHAR(64) NULL,
    version               BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_price_alerts_public_id UNIQUE (public_id),
    CONSTRAINT uk_price_alerts_user_variant UNIQUE (user_id, variant_id),
    CONSTRAINT fk_price_alerts_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_price_alerts_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_price_alerts_status CHECK (status IN ('ACTIVE', 'NOTIFIED', 'CANCELLED')),
    CONSTRAINT ck_price_alerts_prices CHECK (reference_price_minor > 0
        AND (target_price_minor IS NULL OR (target_price_minor > 0 AND target_price_minor < reference_price_minor))),
    INDEX idx_price_alerts_status (status, variant_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
