-- Phase 24: US address check with the USPS Addresses 3.0 API. Off until an admin turns it on and the server has
-- USPS_CLIENT_ID / USPS_CLIENT_SECRET. Addresses keep the result of their last check.

CREATE TABLE address_verification_settings
(
    id                  BIGINT      NOT NULL,
    enabled             BOOLEAN     NOT NULL COMMENT 'Check addresses with USPS when they are saved',
    require_deliverable BOOLEAN     NOT NULL COMMENT 'Refuse addresses USPS says it cannot deliver to',
    updated_at          DATETIME(6) NOT NULL,
    updated_by          VARCHAR(64) NULL,
    version             BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT ck_address_verification_single CHECK (id = 1)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO address_verification_settings (id, enabled, require_deliverable, updated_at)
VALUES (1, FALSE, FALSE, CURRENT_TIMESTAMP(6));

ALTER TABLE addresses
    ADD COLUMN verification_status     VARCHAR(16)  NOT NULL DEFAULT 'NOT_CHECKED',
    ADD COLUMN verification_checked_at DATETIME(6)  NULL,
    ADD COLUMN verification_notes      VARCHAR(255) NULL,
    ADD CONSTRAINT ck_addresses_verification CHECK (verification_status IN
        ('VERIFIED', 'NEEDS_UNIT', 'BAD_UNIT', 'NOT_FOUND', 'UNAVAILABLE', 'NOT_CHECKED'));

ALTER TABLE orders
    ADD COLUMN ship_verification VARCHAR(16) NULL COMMENT 'USPS check of the address when the order was placed';
