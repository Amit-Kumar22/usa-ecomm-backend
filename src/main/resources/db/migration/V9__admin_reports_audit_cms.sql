-- Phase 9: admin dashboard and reports, exchange rates, audit log, store settings and static pages.

-- Rupees per US dollar from a date on, kept by admins. Used only for internal margin and cost reports,
-- never for prices, invoices or tax.
CREATE TABLE exchange_rates
(
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    public_id      CHAR(36)      NOT NULL,
    base_currency  CHAR(3)       NOT NULL,
    quote_currency CHAR(3)       NOT NULL,
    rate           DECIMAL(18, 6) NOT NULL COMMENT 'Units of quote_currency for one base_currency',
    effective_date DATE          NOT NULL,
    note           VARCHAR(255)  NULL,
    created_at     DATETIME(6)   NOT NULL,
    updated_at     DATETIME(6)   NOT NULL,
    created_by     VARCHAR(64)   NULL,
    updated_by     VARCHAR(64)   NULL,
    version        BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_exchange_rates_public_id UNIQUE (public_id),
    CONSTRAINT uk_exchange_rates_pair_date UNIQUE (base_currency, quote_currency, effective_date),
    CONSTRAINT ck_exchange_rates_pair CHECK (base_currency = 'USD' AND quote_currency = 'INR'),
    CONSTRAINT ck_exchange_rates_rate CHECK (rate > 0)
) ENGINE = InnoDB;

-- Who changed what, written in the same transaction as the change. Rows are never updated or deleted.
CREATE TABLE audit_logs
(
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    public_id      CHAR(36)      NOT NULL,
    actor_public_id CHAR(36)     NOT NULL COMMENT 'users.public_id of the staff member',
    actor_roles    VARCHAR(128)  NOT NULL,
    action         VARCHAR(16)   NOT NULL,
    entity_type    VARCHAR(64)   NOT NULL,
    entity_id      VARCHAR(64)   NOT NULL COMMENT 'publicId, or the database id for rows without one',
    changes        JSON          NOT NULL COMMENT '{field: {before, after}}; secrets are masked',
    request_method VARCHAR(8)    NULL,
    request_path   VARCHAR(255)  NULL,
    ip_address     VARCHAR(45)   NULL,
    user_agent     VARCHAR(255)  NULL,
    trace_id       VARCHAR(64)   NULL,
    created_at     DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_audit_logs_public_id UNIQUE (public_id),
    CONSTRAINT ck_audit_logs_action CHECK (action IN ('CREATE', 'UPDATE', 'DELETE')),
    INDEX idx_audit_logs_entity (entity_type, entity_id, id),
    INDEX idx_audit_logs_actor (actor_public_id, id),
    INDEX idx_audit_logs_created (created_at)
) ENGINE = InnoDB;

-- Store-wide settings edited in the admin panel. Without a row the environment defaults apply.
CREATE TABLE store_settings
(
    id                            BIGINT       NOT NULL AUTO_INCREMENT,
    public_id                     CHAR(36)     NOT NULL,
    singleton                     INT          NOT NULL DEFAULT 1,
    currency                      CHAR(3)      NOT NULL,
    min_order_value_minor         BIGINT       NOT NULL,
    free_shipping_threshold_minor BIGINT       NULL COMMENT 'NULL: shipping is never free',
    reservation_ttl_minutes       INT          NOT NULL,
    support_email                 VARCHAR(254) NOT NULL,
    support_whatsapp              VARCHAR(16)  NULL COMMENT 'E.164',
    created_at                    DATETIME(6)  NOT NULL,
    updated_at                    DATETIME(6)  NOT NULL,
    created_by                    VARCHAR(64)  NULL,
    updated_by                    VARCHAR(64)  NULL,
    version                       BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_store_settings_public_id UNIQUE (public_id),
    CONSTRAINT uk_store_settings_singleton UNIQUE (singleton),
    CONSTRAINT ck_store_settings_singleton CHECK (singleton = 1),
    CONSTRAINT ck_store_settings_values CHECK (min_order_value_minor >= 0
        AND (free_shipping_threshold_minor IS NULL OR free_shipping_threshold_minor > 0)
        AND reservation_ttl_minutes BETWEEN 5 AND 120)
) ENGINE = InnoDB;

-- About, policies and terms, written in Markdown by admins.
CREATE TABLE static_pages
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    slug            VARCHAR(32)  NOT NULL,
    title           VARCHAR(120) NOT NULL,
    body            MEDIUMTEXT   NOT NULL COMMENT 'Markdown',
    seo_title       VARCHAR(70)  NULL,
    seo_description VARCHAR(170) NULL,
    published       BOOLEAN      NOT NULL,
    published_at    DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_static_pages_public_id UNIQUE (public_id),
    CONSTRAINT uk_static_pages_slug UNIQUE (slug),
    CONSTRAINT ck_static_pages_slug CHECK (slug IN
        ('about', 'shipping-policy', 'refund-policy', 'privacy-policy', 'terms'))
) ENGINE = InnoDB;

-- What the courier charged us, for the shipping cost report. Entered by staff; NULL until known.
ALTER TABLE shipments
    ADD COLUMN shipping_cost_minor    BIGINT  NULL AFTER tracking_url,
    ADD COLUMN shipping_cost_currency CHAR(3) NULL AFTER shipping_cost_minor,
    ADD CONSTRAINT ck_shipments_cost CHECK ((shipping_cost_minor IS NULL) = (shipping_cost_currency IS NULL)
        AND (shipping_cost_minor IS NULL OR shipping_cost_minor >= 0)
        AND (shipping_cost_currency IS NULL OR shipping_cost_currency IN ('USD', 'INR'))),
    ADD INDEX idx_shipments_shipped (shipped_at);

-- Dashboard and report queries filter by these dates.
ALTER TABLE orders
    ADD INDEX idx_orders_paid_at (paid_at),
    ADD INDEX idx_orders_created_at (created_at);

ALTER TABLE refunds
    ADD INDEX idx_refunds_created (created_at);
