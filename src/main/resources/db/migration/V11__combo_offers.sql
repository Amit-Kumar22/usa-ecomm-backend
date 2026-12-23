-- Phase 12: combo offers ("buy these together and save") and the combo discount on orders.

CREATE TABLE combo_offers
(
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    public_id        CHAR(36)      NOT NULL,
    slug             VARCHAR(140)  NOT NULL,
    name             VARCHAR(160)  NOT NULL,
    description      VARCHAR(1000) NULL,
    image_url        VARCHAR(500)  NULL,
    discount_type    VARCHAR(16)   NOT NULL,
    percent_off      DECIMAL(5, 2) NULL,
    amount_off_minor BIGINT        NULL COMMENT 'Off each complete set',
    currency         CHAR(3)       NOT NULL DEFAULT 'USD',
    valid_from       DATETIME(6)   NULL,
    valid_to         DATETIME(6)   NULL,
    active           BOOLEAN       NOT NULL DEFAULT TRUE,
    sort_order       INT           NOT NULL DEFAULT 0,
    deleted_at       DATETIME(6)   NULL,
    created_at       DATETIME(6)   NOT NULL,
    updated_at       DATETIME(6)   NOT NULL,
    created_by       VARCHAR(64)   NULL,
    updated_by       VARCHAR(64)   NULL,
    version          BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_combo_offers_public_id UNIQUE (public_id),
    CONSTRAINT uk_combo_offers_slug UNIQUE (slug),
    CONSTRAINT ck_combo_offers_value CHECK (
        (discount_type = 'PERCENTAGE' AND percent_off IS NOT NULL AND percent_off > 0 AND percent_off < 100
            AND amount_off_minor IS NULL)
        OR (discount_type = 'FLAT' AND amount_off_minor IS NOT NULL AND amount_off_minor > 0 AND percent_off IS NULL)),
    INDEX idx_combo_offers_live (active, deleted_at, sort_order)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE combo_offer_items
(
    combo_offer_id BIGINT NOT NULL,
    variant_id     BIGINT NOT NULL,
    quantity       INT    NOT NULL,
    PRIMARY KEY (combo_offer_id, variant_id),
    CONSTRAINT fk_combo_offer_items_combo FOREIGN KEY (combo_offer_id) REFERENCES combo_offers (id) ON DELETE CASCADE,
    CONSTRAINT fk_combo_offer_items_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_combo_offer_items_quantity CHECK (quantity BETWEEN 1 AND 20),
    INDEX idx_combo_offer_items_variant (variant_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

ALTER TABLE orders
    ADD COLUMN combo_discount_minor BIGINT NOT NULL DEFAULT 0 AFTER item_discount_minor,
    DROP CHECK ck_orders_total;
ALTER TABLE orders
    ADD CONSTRAINT ck_orders_combo_discount CHECK (combo_discount_minor >= 0),
    ADD CONSTRAINT ck_orders_total CHECK (total_minor = items_subtotal_minor - item_discount_minor - combo_discount_minor
        - coupon_discount_minor + shipping_fee_minor + packaging_fee_minor + import_duties_minor + customs_fees_minor
        + sales_tax_minor);

ALTER TABLE order_items
    ADD COLUMN combo_discount_minor BIGINT NOT NULL DEFAULT 0 AFTER unit_price_minor,
    DROP CHECK ck_order_items_amounts;
ALTER TABLE order_items
    ADD CONSTRAINT ck_order_items_amounts CHECK (quantity > 0 AND unit_price_minor >= 0
        AND regular_unit_price_minor >= unit_price_minor AND combo_discount_minor >= 0 AND coupon_discount_minor >= 0
        AND import_duty_minor >= 0 AND net_amount_minor >= 0
        AND net_amount_minor = unit_price_minor * quantity - combo_discount_minor - coupon_discount_minor);
