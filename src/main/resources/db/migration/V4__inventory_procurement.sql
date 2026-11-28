-- Phase 4: batch/expiry inventory, procurement from Bihar suppliers, reservations and the
-- immutable stock ledger. Replaces the Phase 3 inventory_levels foundation.

-- ---------------------------------------------------------------------------------------------
-- Warehouses: full address and contact. The origin warehouse is created at startup from
-- configuration (OriginWarehouseBootstrap), so the Phase 3 seed row is removed here.
-- ---------------------------------------------------------------------------------------------
DROP TABLE inventory_levels;

DELETE FROM warehouses WHERE code = 'IN-BR-PAT-01';

ALTER TABLE warehouses
    DROP CHECK ck_warehouses_type,
    ADD COLUMN address_line1 VARCHAR(120) NULL AFTER type,
    ADD COLUMN address_line2 VARCHAR(120) NULL AFTER address_line1,
    ADD COLUMN postal_code   VARCHAR(12)  NULL AFTER city,
    ADD COLUMN contact_name  VARCHAR(120) NULL AFTER time_zone,
    ADD COLUMN contact_phone VARCHAR(16)  NULL AFTER contact_name,
    ADD COLUMN contact_email VARCHAR(254) NULL AFTER contact_phone;

ALTER TABLE warehouses
    ADD CONSTRAINT ck_warehouses_type CHECK (type IN ('ORIGIN', 'FULFILMENT_HUB'));

-- ---------------------------------------------------------------------------------------------
-- Document numbers (PO-2026-000001, GRN-2026-000001, ...). Incremented atomically with
-- LAST_INSERT_ID(), so numbers never collide across concurrent requests or instances.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE document_sequences
(
    name       VARCHAR(32) NOT NULL,
    next_value BIGINT      NOT NULL,
    PRIMARY KEY (name)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO document_sequences (name, next_value)
VALUES ('PURCHASE_ORDER', 0),
       ('GOODS_RECEIPT', 0),
       ('SUPPLIER', 0);

-- ---------------------------------------------------------------------------------------------
-- Suppliers: local Bihar producers. bank_details holds AES-256-GCM ciphertext of a JSON document
-- (account holder, bank, account number, IFSC); the key comes from DATA_ENCRYPTION_KEY.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE suppliers
(
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    public_id        CHAR(36)     NOT NULL,
    code             VARCHAR(32)  NOT NULL,
    name             VARCHAR(160) NOT NULL,
    contact_person   VARCHAR(120) NULL,
    phone            VARCHAR(16)  NULL COMMENT 'E.164',
    email            VARCHAR(254) NULL,
    address_line1    VARCHAR(120) NULL,
    address_line2    VARCHAR(120) NULL,
    city             VARCHAR(64)  NULL,
    district         VARCHAR(64)  NULL,
    state            VARCHAR(64)  NULL,
    postal_code      CHAR(6)      NULL COMMENT 'Indian PIN code',
    gstin            CHAR(15)     NULL,
    fssai_license_no CHAR(14)     NULL,
    fssai_valid_until DATE        NULL,
    bank_details     TEXT         NULL COMMENT 'AES-GCM encrypted JSON',
    rating           INT          NULL,
    notes            VARCHAR(1000) NULL,
    active           BOOLEAN      NOT NULL DEFAULT TRUE,
    deleted_at       DATETIME(6)  NULL,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    created_by       VARCHAR(64)  NULL,
    updated_by       VARCHAR(64)  NULL,
    version          BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_suppliers_public_id UNIQUE (public_id),
    CONSTRAINT uk_suppliers_code UNIQUE (code),
    CONSTRAINT ck_suppliers_rating CHECK (rating IS NULL OR rating BETWEEN 1 AND 5),
    CONSTRAINT ck_suppliers_gstin CHECK (gstin IS NULL OR REGEXP_LIKE(gstin, '^[0-9]{2}[A-Z0-9]{13}$')),
    CONSTRAINT ck_suppliers_fssai CHECK (fssai_license_no IS NULL OR REGEXP_LIKE(fssai_license_no, '^[0-9]{14}$')),
    INDEX idx_suppliers_name (name)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Purchase orders (INR)
-- ---------------------------------------------------------------------------------------------
CREATE TABLE purchase_orders
(
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    public_id          CHAR(36)      NOT NULL,
    po_number          VARCHAR(32)   NOT NULL,
    supplier_id        BIGINT        NOT NULL,
    warehouse_id       BIGINT        NOT NULL,
    status             VARCHAR(24)   NOT NULL,
    expected_date      DATE          NULL,
    currency           CHAR(3)       NOT NULL DEFAULT 'INR',
    total_amount_minor BIGINT        NOT NULL DEFAULT 0,
    notes              VARCHAR(1000) NULL,
    sent_at            DATETIME(6)   NULL,
    cancelled_at       DATETIME(6)   NULL,
    cancel_reason      VARCHAR(500)  NULL,
    created_at         DATETIME(6)   NOT NULL,
    updated_at         DATETIME(6)   NOT NULL,
    created_by         VARCHAR(64)   NULL,
    updated_by         VARCHAR(64)   NULL,
    version            BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_purchase_orders_public_id UNIQUE (public_id),
    CONSTRAINT uk_purchase_orders_number UNIQUE (po_number),
    CONSTRAINT fk_purchase_orders_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers (id),
    CONSTRAINT fk_purchase_orders_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT ck_purchase_orders_status CHECK (status IN
        ('DRAFT', 'SENT', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CANCELLED')),
    CONSTRAINT ck_purchase_orders_currency CHECK (currency = 'INR'),
    INDEX idx_purchase_orders_status (status, created_at),
    INDEX idx_purchase_orders_supplier (supplier_id, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE purchase_order_items
(
    id                BIGINT      NOT NULL AUTO_INCREMENT,
    public_id         CHAR(36)    NOT NULL,
    purchase_order_id BIGINT      NOT NULL,
    variant_id        BIGINT      NOT NULL,
    qty_ordered       INT         NOT NULL,
    qty_received      INT         NOT NULL DEFAULT 0,
    unit_cost_minor   BIGINT      NOT NULL COMMENT 'INR paise',
    created_at        DATETIME(6) NOT NULL,
    updated_at        DATETIME(6) NOT NULL,
    created_by        VARCHAR(64) NULL,
    updated_by        VARCHAR(64) NULL,
    version           BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_purchase_order_items_public_id UNIQUE (public_id),
    CONSTRAINT uk_purchase_order_items_variant UNIQUE (purchase_order_id, variant_id),
    CONSTRAINT fk_purchase_order_items_po FOREIGN KEY (purchase_order_id) REFERENCES purchase_orders (id),
    CONSTRAINT fk_purchase_order_items_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_purchase_order_items_qty CHECK (qty_ordered > 0 AND qty_received >= 0 AND qty_received <= qty_ordered),
    CONSTRAINT ck_purchase_order_items_cost CHECK (unit_cost_minor >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Goods receipts (GRN). Each received line creates one stock batch.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE goods_receipts
(
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    public_id         CHAR(36)      NOT NULL,
    grn_number        VARCHAR(32)   NOT NULL,
    purchase_order_id BIGINT        NOT NULL,
    warehouse_id      BIGINT        NOT NULL,
    received_at       DATETIME(6)   NOT NULL,
    notes             VARCHAR(1000) NULL,
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    created_by        VARCHAR(64)   NULL,
    updated_by        VARCHAR(64)   NULL,
    version           BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_goods_receipts_public_id UNIQUE (public_id),
    CONSTRAINT uk_goods_receipts_number UNIQUE (grn_number),
    CONSTRAINT fk_goods_receipts_po FOREIGN KEY (purchase_order_id) REFERENCES purchase_orders (id),
    CONSTRAINT fk_goods_receipts_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouses (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Stock batches. qty_available is good stock on hand (including reserved units);
-- sellable stock = qty_available - qty_reserved of PASSED, ACTIVE, not-near-expiry batches.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE stock_batches
(
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    public_id          CHAR(36)     NOT NULL,
    warehouse_id       BIGINT       NOT NULL,
    variant_id         BIGINT       NOT NULL,
    supplier_id        BIGINT       NULL,
    goods_receipt_id   BIGINT       NULL,
    po_item_id         BIGINT       NULL,
    batch_no           VARCHAR(64)  NOT NULL,
    manufacturing_date DATE         NULL,
    expiry_date        DATE         NOT NULL,
    qty_received       INT          NOT NULL,
    qty_available      INT          NOT NULL,
    qty_reserved       INT          NOT NULL DEFAULT 0,
    qty_damaged        INT          NOT NULL DEFAULT 0,
    unit_cost_minor    BIGINT       NOT NULL COMMENT 'INR paise',
    qc_status          VARCHAR(16)  NOT NULL,
    qc_notes           VARCHAR(500) NULL,
    qc_checked_at      DATETIME(6)  NULL,
    qc_checked_by      VARCHAR(64)  NULL,
    status             VARCHAR(16)  NOT NULL,
    created_at         DATETIME(6)  NOT NULL,
    updated_at         DATETIME(6)  NOT NULL,
    created_by         VARCHAR(64)  NULL,
    updated_by         VARCHAR(64)  NULL,
    version            BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_stock_batches_public_id UNIQUE (public_id),
    CONSTRAINT uk_stock_batches_batch_no UNIQUE (warehouse_id, variant_id, batch_no),
    CONSTRAINT fk_stock_batches_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_stock_batches_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT fk_stock_batches_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers (id),
    CONSTRAINT fk_stock_batches_grn FOREIGN KEY (goods_receipt_id) REFERENCES goods_receipts (id),
    CONSTRAINT fk_stock_batches_po_item FOREIGN KEY (po_item_id) REFERENCES purchase_order_items (id),
    CONSTRAINT ck_stock_batches_qty CHECK (qty_received > 0 AND qty_available >= 0 AND qty_reserved >= 0
        AND qty_damaged >= 0 AND qty_reserved <= qty_available),
    CONSTRAINT ck_stock_batches_dates CHECK (manufacturing_date IS NULL OR manufacturing_date <= expiry_date),
    CONSTRAINT ck_stock_batches_qc CHECK (qc_status IN ('PENDING', 'PASSED', 'FAILED')),
    CONSTRAINT ck_stock_batches_status CHECK (status IN ('ACTIVE', 'EXPIRED')),
    INDEX idx_stock_batches_fefo (variant_id, status, qc_status, expiry_date),
    INDEX idx_stock_batches_expiry (status, expiry_date)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Per-variant low-stock threshold; variants without a row use app.inventory.default-low-stock-threshold.
CREATE TABLE variant_inventory_settings
(
    variant_id          BIGINT      NOT NULL,
    low_stock_threshold INT         NOT NULL,
    updated_at          DATETIME(6) NOT NULL,
    updated_by          VARCHAR(64) NULL,
    PRIMARY KEY (variant_id),
    CONSTRAINT fk_variant_inventory_settings_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_variant_inventory_settings_threshold CHECK (low_stock_threshold >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Reservations: one row per (order, batch) allocation.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE inventory_reservations
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    order_reference VARCHAR(64)  NOT NULL,
    warehouse_id    BIGINT       NOT NULL,
    variant_id      BIGINT       NOT NULL,
    batch_id        BIGINT       NOT NULL,
    quantity        INT          NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    expires_at      DATETIME(6)  NULL COMMENT 'NULL once confirmed',
    closed_at       DATETIME(6)  NULL,
    close_reason    VARCHAR(255) NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_inventory_reservations_public_id UNIQUE (public_id),
    CONSTRAINT fk_inventory_reservations_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_inventory_reservations_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT fk_inventory_reservations_batch FOREIGN KEY (batch_id) REFERENCES stock_batches (id),
    CONSTRAINT ck_inventory_reservations_qty CHECK (quantity > 0),
    CONSTRAINT ck_inventory_reservations_status CHECK (status IN
        ('ACTIVE', 'CONFIRMED', 'RELEASED', 'EXPIRED', 'CONSUMED')),
    INDEX idx_inventory_reservations_order (order_reference, status),
    INDEX idx_inventory_reservations_expiry (status, expires_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Stock adjustments; those above the value threshold wait for ADMIN approval.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE stock_adjustments
(
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    public_id      CHAR(36)     NOT NULL,
    batch_id       BIGINT       NOT NULL,
    quantity_delta INT          NOT NULL,
    value_minor    BIGINT       NOT NULL COMMENT 'abs(delta) x unit cost, INR paise',
    reason         VARCHAR(500) NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    requested_by   VARCHAR(64)  NOT NULL,
    decided_by     VARCHAR(64)  NULL,
    decided_at     DATETIME(6)  NULL,
    decision_note  VARCHAR(500) NULL,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    created_by     VARCHAR(64)  NULL,
    updated_by     VARCHAR(64)  NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_stock_adjustments_public_id UNIQUE (public_id),
    CONSTRAINT fk_stock_adjustments_batch FOREIGN KEY (batch_id) REFERENCES stock_batches (id),
    CONSTRAINT ck_stock_adjustments_delta CHECK (quantity_delta <> 0),
    CONSTRAINT ck_stock_adjustments_status CHECK (status IN ('PENDING_APPROVAL', 'APPLIED', 'REJECTED')),
    INDEX idx_stock_adjustments_status (status, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Stock ledger: append-only. Every quantity change on a batch writes one row with the deltas and
-- the resulting balances. The application never updates or deletes rows (immutable entity and an
-- insert-only repository); database triggers are not used because they need SUPER when binary
-- logging is on.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE stock_movements
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    movement_type   VARCHAR(16)  NOT NULL,
    warehouse_id    BIGINT       NOT NULL,
    variant_id      BIGINT       NOT NULL,
    batch_id        BIGINT       NOT NULL,
    quantity        INT          NOT NULL,
    available_delta INT          NOT NULL,
    reserved_delta  INT          NOT NULL,
    damaged_delta   INT          NOT NULL,
    available_after INT          NOT NULL,
    reserved_after  INT          NOT NULL,
    reference_type  VARCHAR(24)  NOT NULL,
    reference_id    VARCHAR(64)  NULL,
    reason          VARCHAR(500) NULL,
    occurred_at     DATETIME(6)  NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_stock_movements_public_id UNIQUE (public_id),
    CONSTRAINT fk_stock_movements_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_stock_movements_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT fk_stock_movements_batch FOREIGN KEY (batch_id) REFERENCES stock_batches (id),
    CONSTRAINT ck_stock_movements_type CHECK (movement_type IN
        ('RECEIPT', 'RESERVE', 'RELEASE', 'PICK', 'SHIP', 'RETURN', 'ADJUSTMENT', 'DAMAGE', 'EXPIRED')),
    CONSTRAINT ck_stock_movements_quantity CHECK (quantity > 0),
    INDEX idx_stock_movements_variant (variant_id, occurred_at),
    INDEX idx_stock_movements_batch (batch_id, occurred_at),
    INDEX idx_stock_movements_type (movement_type, occurred_at),
    INDEX idx_stock_movements_reference (reference_type, reference_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- ShedLock: scheduled jobs run on one instance at a time.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE shedlock
(
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMP(3) NOT NULL,
    locked_at  TIMESTAMP(3) NOT NULL,
    locked_by  VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
