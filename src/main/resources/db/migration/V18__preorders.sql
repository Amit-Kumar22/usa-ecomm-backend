-- Phase 20: pre-orders. Staff switch pre-order on per variant. When a variant has no sellable stock, customers can
-- still order up to max_quantity units; those lines hold no batch until stock arrives, then a job allocates them.

CREATE TABLE variant_preorders
(
    variant_id   BIGINT       NOT NULL,
    enabled      BOOLEAN      NOT NULL,
    ships_on     DATE         NULL COMMENT 'Expected dispatch date shown to customers',
    max_quantity INT          NOT NULL COMMENT 'Units that can be pre-ordered in total',
    note         VARCHAR(300) NULL COMMENT 'Shown to customers, e.g. New harvest arrives in March',
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    created_by   VARCHAR(64)  NULL,
    updated_by   VARCHAR(64)  NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (variant_id),
    CONSTRAINT fk_variant_preorders_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_variant_preorders_max CHECK (max_quantity >= 0 AND max_quantity <= 100000)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE preorder_holds
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    order_reference VARCHAR(64) NOT NULL,
    variant_id      BIGINT      NOT NULL,
    quantity        INT         NOT NULL,
    status          VARCHAR(16) NOT NULL,
    created_at      DATETIME(6) NOT NULL,
    updated_at      DATETIME(6) NOT NULL,
    allocated_at    DATETIME(6) NULL,
    released_at     DATETIME(6) NULL,
    release_reason  VARCHAR(200) NULL,
    version         BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_preorder_holds_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_preorder_holds_status CHECK (status IN ('ACTIVE', 'CONFIRMED', 'ALLOCATED', 'RELEASED')),
    CONSTRAINT ck_preorder_holds_quantity CHECK (quantity > 0),
    INDEX idx_preorder_holds_reference (order_reference),
    INDEX idx_preorder_holds_variant_status (variant_id, status),
    INDEX idx_preorder_holds_status (status, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
