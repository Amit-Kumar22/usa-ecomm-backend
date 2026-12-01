-- Phase 7: order lifecycle and history, warehouse fulfilment, shipments, documents and issue reports.

-- ---------------------------------------------------------------------------------------------
-- Orders: payment status is now separate, so a partial refund no longer hides where the parcel is.
-- ---------------------------------------------------------------------------------------------
ALTER TABLE orders
    DROP CHECK ck_orders_status,
    ADD COLUMN payment_status VARCHAR(24)  NOT NULL DEFAULT 'UNPAID' AFTER status,
    ADD COLUMN held_from      VARCHAR(24)  NULL COMMENT 'Where an order on hold continues' AFTER payment_status,
    ADD COLUMN shipped_at     DATETIME(6)  NULL,
    ADD COLUMN delivered_at   DATETIME(6)  NULL,
    ADD COLUMN cancelled_at   DATETIME(6)  NULL,
    ADD COLUMN cancel_reason  VARCHAR(500) NULL;

UPDATE orders o
    JOIN payments p ON p.order_id = o.id AND p.settles_order = TRUE
SET o.payment_status = CASE p.status
    WHEN 'REFUNDED' THEN 'REFUNDED'
    WHEN 'PARTIALLY_REFUNDED' THEN 'PARTIALLY_REFUNDED'
    ELSE 'PAID' END;

UPDATE orders SET payment_status = 'PENDING' WHERE status = 'PAYMENT_PENDING_REVIEW';

-- Nothing could be shipped before this phase, so partially refunded orders continue as paid.
UPDATE orders SET status = 'PAID' WHERE status = 'PARTIALLY_REFUNDED';

ALTER TABLE orders
    ADD CONSTRAINT ck_orders_status CHECK (status IN
    ('PENDING_PAYMENT', 'PAYMENT_PENDING_REVIEW', 'PAID', 'PROCESSING', 'PACKED', 'SHIPPED', 'IN_TRANSIT',
     'CUSTOMS_CLEARANCE', 'OUT_FOR_DELIVERY', 'DELIVERED', 'DELIVERY_FAILED', 'RETURNED_TO_ORIGIN', 'ON_HOLD',
     'CANCELLED', 'REFUNDED', 'EXPIRED')),
    ADD CONSTRAINT ck_orders_payment_status CHECK (payment_status IN
        ('UNPAID', 'PENDING', 'PAID', 'PARTIALLY_REFUNDED', 'REFUNDED')),
    ADD CONSTRAINT ck_orders_held_from CHECK (held_from IS NULL
        OR (status = 'ON_HOLD' AND held_from IN ('PAID', 'PROCESSING', 'PACKED'))),
    ADD INDEX idx_orders_status_created (status, created_at),
    ADD INDEX idx_orders_payment_status (payment_status, created_at),
    ADD INDEX idx_orders_ship_state (ship_state_code, created_at);

ALTER TABLE order_items
    ADD COLUMN net_weight_g INT NULL COMMENT 'Per unit, needed for customs' AFTER import_duty_minor;

UPDATE order_items i
    JOIN product_variants v ON v.id = i.variant_id
SET i.net_weight_g = v.net_weight_g;

ALTER TABLE order_items
    MODIFY COLUMN net_weight_g INT NOT NULL COMMENT 'Per unit, needed for customs';

CREATE TABLE order_status_history
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    public_id  CHAR(36)     NOT NULL,
    order_id   BIGINT       NOT NULL,
    from_status VARCHAR(24) NULL COMMENT 'NULL for the first entry',
    to_status  VARCHAR(24)  NOT NULL,
    actor_type VARCHAR(16)  NOT NULL,
    actor_id   VARCHAR(64)  NULL,
    note       VARCHAR(500) NULL,
    override   BOOLEAN      NOT NULL DEFAULT FALSE COMMENT 'Forced by a SUPER_ADMIN',
    occurred_at DATETIME(6) NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_order_status_history_public_id UNIQUE (public_id),
    CONSTRAINT fk_order_status_history_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT ck_order_status_history_actor CHECK (actor_type IN ('CUSTOMER', 'STAFF', 'SYSTEM', 'PAYMENT')),
    INDEX idx_order_status_history_order (order_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Earlier changes were not recorded, so existing orders start with their current status.
INSERT INTO order_status_history (public_id, order_id, from_status, to_status, actor_type, note, override, occurred_at,
                                  created_at, updated_at, created_by, updated_by, version)
SELECT UUID(), id, NULL, status, 'SYSTEM', 'Status when history recording started', FALSE, UTC_TIMESTAMP(6),
       UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 'system', 'system', 0
FROM orders;

CREATE TABLE order_notes
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    public_id  CHAR(36)     NOT NULL,
    order_id   BIGINT       NOT NULL,
    author_id  VARCHAR(64)  NOT NULL,
    note       VARCHAR(2000) NOT NULL COMMENT 'Internal; never shown to customers',
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_order_notes_public_id UNIQUE (public_id),
    CONSTRAINT fk_order_notes_order FOREIGN KEY (order_id) REFERENCES orders (id),
    INDEX idx_order_notes_order (order_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Exporter details printed on invoices. At most one row, and none until an admin enters them.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE company_settings
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    public_id  CHAR(36)     NOT NULL,
    singleton  INT          NOT NULL DEFAULT 1,
    legal_name VARCHAR(160) NOT NULL,
    address_line1 VARCHAR(120) NOT NULL,
    address_line2 VARCHAR(120) NULL,
    city       VARCHAR(64)  NOT NULL,
    state      VARCHAR(64)  NOT NULL,
    postal_code VARCHAR(12) NOT NULL,
    country_code CHAR(2)    NOT NULL,
    phone      VARCHAR(16)  NOT NULL,
    email      VARCHAR(254) NOT NULL,
    iec        CHAR(10)     NULL COMMENT 'Importer Exporter Code',
    gstin      CHAR(15)     NULL,
    fssai_license_no CHAR(14) NULL,
    fda_registration_no VARCHAR(20) NULL COMMENT 'US FDA food facility registration',
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_company_settings_public_id UNIQUE (public_id),
    CONSTRAINT uk_company_settings_singleton UNIQUE (singleton),
    CONSTRAINT ck_company_settings_singleton CHECK (singleton = 1)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Shipments. The ORIGINAL shipment moves its order; a RESHIP replaces items and leaves the order's
-- status alone. stock_reference is the reservation reference of its stock.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE shipments
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    public_id  CHAR(36)     NOT NULL,
    order_id   BIGINT       NOT NULL,
    kind       VARCHAR(16)  NOT NULL,
    status     VARCHAR(24)  NOT NULL,
    stock_reference VARCHAR(64) NOT NULL,
    box_name   VARCHAR(64)  NULL,
    length_mm  INT          NULL,
    width_mm   INT          NULL,
    height_mm  INT          NULL,
    gross_weight_g INT      NULL,
    packed_at  DATETIME(6)  NULL,
    provider   VARCHAR(32)  NULL,
    carrier    VARCHAR(64)  NULL,
    tracking_number VARCHAR(64) NULL,
    tracking_url VARCHAR(512) NULL,
    prior_notice_number VARCHAR(32) NULL COMMENT 'US FDA Prior Notice confirmation',
    shipped_at DATETIME(6)  NULL,
    delivered_at DATETIME(6) NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_shipments_public_id UNIQUE (public_id),
    CONSTRAINT uk_shipments_stock_reference UNIQUE (stock_reference),
    CONSTRAINT uk_shipments_tracking UNIQUE (carrier, tracking_number),
    CONSTRAINT fk_shipments_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT ck_shipments_kind CHECK (kind IN ('ORIGINAL', 'RESHIP')),
    CONSTRAINT ck_shipments_status CHECK (status IN ('READY', 'PICKING', 'PACKED', 'BOOKED', 'SHIPPED', 'IN_TRANSIT', 'CUSTOMS_CLEARANCE',
        'OUT_FOR_DELIVERY', 'DELIVERED', 'DELIVERY_FAILED', 'RETURNED_TO_ORIGIN', 'CANCELLED')),
    CONSTRAINT ck_shipments_box CHECK (packed_at IS NULL
        OR (length_mm > 0 AND width_mm > 0 AND height_mm > 0 AND gross_weight_g > 0)),
    INDEX idx_shipments_order (order_id, id),
    INDEX idx_shipments_status (status, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE shipment_items
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    public_id  CHAR(36)     NOT NULL,
    shipment_id BIGINT      NOT NULL,
    order_item_id BIGINT    NOT NULL,
    quantity   INT          NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_shipment_items_public_id UNIQUE (public_id),
    CONSTRAINT uk_shipment_items UNIQUE (shipment_id, order_item_id),
    CONSTRAINT fk_shipment_items_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
    CONSTRAINT fk_shipment_items_order_item FOREIGN KEY (order_item_id) REFERENCES order_items (id),
    CONSTRAINT ck_shipment_items_quantity CHECK (quantity > 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE shipment_picks
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    public_id  CHAR(36)     NOT NULL,
    shipment_id BIGINT      NOT NULL,
    batch_id   BIGINT       NOT NULL,
    variant_id BIGINT       NOT NULL,
    qty_required INT        NOT NULL,
    qty_picked INT          NOT NULL DEFAULT 0,
    picked_by  VARCHAR(64)  NULL,
    picked_at  DATETIME(6)  NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_shipment_picks_public_id UNIQUE (public_id),
    CONSTRAINT uk_shipment_picks_batch UNIQUE (shipment_id, batch_id),
    CONSTRAINT fk_shipment_picks_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
    CONSTRAINT fk_shipment_picks_batch FOREIGN KEY (batch_id) REFERENCES stock_batches (id),
    CONSTRAINT fk_shipment_picks_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_shipment_picks_quantity CHECK (qty_required > 0 AND qty_picked >= 0 AND qty_picked <= qty_required)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE shipment_events
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    public_id  CHAR(36)     NOT NULL,
    shipment_id BIGINT      NOT NULL,
    status     VARCHAR(24)  NOT NULL,
    description VARCHAR(255) NOT NULL,
    location   VARCHAR(120) NULL,
    occurred_at DATETIME(6) NOT NULL,
    recorded_by VARCHAR(64) NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_shipment_events_public_id UNIQUE (public_id),
    CONSTRAINT uk_shipment_events UNIQUE (shipment_id, status, occurred_at),
    CONSTRAINT fk_shipment_events_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- PDF documents. The files are encrypted (AES-256-GCM), because media storage is public.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE order_documents
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    public_id  CHAR(36)     NOT NULL,
    order_id   BIGINT       NOT NULL,
    shipment_id BIGINT      NULL COMMENT 'NULL for the customer invoice',
    type       VARCHAR(24)  NOT NULL,
    document_number VARCHAR(48) NOT NULL,
    file_key   VARCHAR(255) NOT NULL,
    size_bytes INT          NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_order_documents_public_id UNIQUE (public_id),
    CONSTRAINT uk_order_documents_file UNIQUE (file_key),
    CONSTRAINT fk_order_documents_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_order_documents_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
    CONSTRAINT ck_order_documents_type CHECK (type IN ('CUSTOMER_INVOICE', 'COMMERCIAL_INVOICE', 'PACKING_LIST')),
    INDEX idx_order_documents_order (order_id, type, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Issue reports (food cannot be returned). Photos are encrypted too.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE order_issues
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    public_id  CHAR(36)     NOT NULL,
    order_id   BIGINT       NOT NULL,
    user_id    BIGINT       NOT NULL,
    type       VARCHAR(16)  NOT NULL,
    description VARCHAR(2000) NOT NULL,
    status     VARCHAR(24)  NOT NULL,
    resolution_note VARCHAR(1000) NULL COMMENT 'Shown to the customer',
    decided_by VARCHAR(64)  NULL,
    decided_at DATETIME(6)  NULL,
    refund_id  BIGINT       NULL,
    reshipment_id BIGINT    NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_order_issues_public_id UNIQUE (public_id),
    CONSTRAINT fk_order_issues_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_order_issues_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_order_issues_refund FOREIGN KEY (refund_id) REFERENCES refunds (id),
    CONSTRAINT fk_order_issues_reshipment FOREIGN KEY (reshipment_id) REFERENCES shipments (id),
    CONSTRAINT ck_order_issues_type CHECK (type IN ('DAMAGED', 'WRONG_ITEM', 'MISSING_ITEM')),
    CONSTRAINT ck_order_issues_status CHECK (status IN ('OPEN', 'REFUND_APPROVED', 'RESHIP_APPROVED', 'REJECTED')),
    INDEX idx_order_issues_status (status, created_at),
    INDEX idx_order_issues_order (order_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE order_issue_items
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    public_id  CHAR(36)     NOT NULL,
    issue_id   BIGINT       NOT NULL,
    order_item_id BIGINT    NOT NULL,
    quantity   INT          NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_order_issue_items_public_id UNIQUE (public_id),
    CONSTRAINT uk_order_issue_items UNIQUE (issue_id, order_item_id),
    CONSTRAINT fk_order_issue_items_issue FOREIGN KEY (issue_id) REFERENCES order_issues (id),
    CONSTRAINT fk_order_issue_items_order_item FOREIGN KEY (order_item_id) REFERENCES order_items (id),
    CONSTRAINT ck_order_issue_items_quantity CHECK (quantity > 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE order_issue_photos
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    public_id  CHAR(36)     NOT NULL,
    order_id   BIGINT       NOT NULL,
    user_id    BIGINT       NOT NULL,
    issue_id   BIGINT       NULL COMMENT 'NULL until used in a report',
    file_key   VARCHAR(255) NOT NULL,
    content_type VARCHAR(32) NOT NULL,
    size_bytes INT          NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_order_issue_photos_public_id UNIQUE (public_id),
    CONSTRAINT uk_order_issue_photos_file UNIQUE (file_key),
    CONSTRAINT fk_order_issue_photos_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_order_issue_photos_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_order_issue_photos_issue FOREIGN KEY (issue_id) REFERENCES order_issues (id),
    INDEX idx_order_issue_photos_order (order_id, issue_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO document_sequences (name, next_value)
VALUES ('INVOICE', 0);
