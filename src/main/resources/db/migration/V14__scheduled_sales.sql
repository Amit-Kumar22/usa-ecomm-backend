-- Phase 16: scheduled and flash sales. At the start a job lowers the variants' prices (keeping the old price as
-- compare-at, so the storefront shows a strike-through) and at the end puts them back.

CREATE TABLE sales
(
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    public_id   CHAR(36)     NOT NULL,
    slug        VARCHAR(140) NOT NULL,
    name        VARCHAR(120) NOT NULL,
    description VARCHAR(500) NULL,
    banner_url  VARCHAR(500) NULL,
    percent_off DECIMAL(5, 2) NOT NULL,
    starts_at   DATETIME(6)  NOT NULL,
    ends_at     DATETIME(6)  NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    started_at  DATETIME(6)  NULL,
    ended_at    DATETIME(6)  NULL,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    created_by  VARCHAR(64)  NULL,
    updated_by  VARCHAR(64)  NULL,
    version     BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_sales_public_id UNIQUE (public_id),
    CONSTRAINT uk_sales_slug UNIQUE (slug),
    CONSTRAINT ck_sales_percent CHECK (percent_off > 0 AND percent_off <= 90),
    CONSTRAINT ck_sales_window CHECK (ends_at > starts_at),
    CONSTRAINT ck_sales_status CHECK (status IN ('SCHEDULED', 'RUNNING', 'ENDED', 'CANCELLED')),
    INDEX idx_sales_status (status, starts_at),
    INDEX idx_sales_ends (status, ends_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- What the sale covers, as chosen by the admin.
CREATE TABLE sale_products
(
    sale_id    BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    PRIMARY KEY (sale_id, product_id),
    CONSTRAINT fk_sale_products_sale FOREIGN KEY (sale_id) REFERENCES sales (id) ON DELETE CASCADE,
    CONSTRAINT fk_sale_products_product FOREIGN KEY (product_id) REFERENCES products (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Prices changed by a running sale, to put them back at the end.
CREATE TABLE sale_price_changes
(
    sale_id                 BIGINT      NOT NULL,
    variant_id              BIGINT      NOT NULL,
    original_price_minor    BIGINT      NOT NULL,
    original_compare_minor  BIGINT      NULL,
    sale_price_minor        BIGINT      NOT NULL,
    restored                BOOLEAN     NOT NULL DEFAULT FALSE,
    PRIMARY KEY (sale_id, variant_id),
    CONSTRAINT fk_sale_price_changes_sale FOREIGN KEY (sale_id) REFERENCES sales (id) ON DELETE CASCADE,
    CONSTRAINT fk_sale_price_changes_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_sale_price_changes_price CHECK (sale_price_minor > 0 AND sale_price_minor < original_price_minor),
    INDEX idx_sale_price_changes_variant (variant_id, restored)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
