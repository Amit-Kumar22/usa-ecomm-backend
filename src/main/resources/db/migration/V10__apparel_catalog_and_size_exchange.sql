-- Phase 10: clothing (lehenga, chunari, kurta, ...) next to food.
-- Products get a type and clothing details, variants a size and colour, stock batches may have no
-- expiry date, and customers can ask to exchange clothes for another size.

ALTER TABLE products
    ADD COLUMN product_type       VARCHAR(16)  NOT NULL DEFAULT 'FOOD' AFTER status,
    ADD COLUMN gender             VARCHAR(16)  NULL,
    ADD COLUMN fabric             VARCHAR(80)  NULL COMMENT 'Main fabric for filters, e.g. Silk',
    ADD COLUMN fabric_composition VARCHAR(200) NULL COMMENT 'Fibre content for labels and customs, e.g. 100% silk',
    ADD COLUMN work_type          VARCHAR(120) NULL COMMENT 'Zari, gota patti, bandhani, ...',
    ADD COLUMN set_contents       VARCHAR(200) NULL COMMENT 'What the set includes, e.g. Lehenga, choli, dupatta',
    ADD COLUMN stitch_type        VARCHAR(16)  NULL,
    ADD COLUMN care_instructions  VARCHAR(500) NULL,
    ADD COLUMN size_chart         TEXT         NULL COMMENT 'JSON: unit, columns and one row per size',
    ADD CONSTRAINT ck_products_type CHECK (product_type IN ('FOOD', 'APPAREL')),
    ADD CONSTRAINT ck_products_gender CHECK (gender IS NULL OR gender IN ('WOMEN', 'MEN', 'GIRLS', 'BOYS', 'UNISEX')),
    ADD CONSTRAINT ck_products_stitch_type CHECK (stitch_type IS NULL
        OR stitch_type IN ('STITCHED', 'SEMI_STITCHED', 'UNSTITCHED')),
    ADD INDEX idx_products_type (product_type, status);

ALTER TABLE product_variants
    ADD COLUMN size_label VARCHAR(20) NULL,
    ADD COLUMN colour     VARCHAR(40) NULL,
    ADD COLUMN colour_hex CHAR(7)     NULL,
    ADD CONSTRAINT ck_product_variants_colour_hex CHECK (colour_hex IS NULL
        OR REGEXP_LIKE(colour_hex, '^#[0-9A-F]{6}$', 'c')),
    ADD INDEX idx_product_variants_size (size_label),
    ADD INDEX idx_product_variants_colour (colour);

-- Clothes do not expire. Batches without an expiry date are used oldest first.
ALTER TABLE stock_batches
    MODIFY expiry_date DATE NULL;

-- Fibre content at the time of the order, for the commercial invoice.
ALTER TABLE order_items
    ADD COLUMN material VARCHAR(200) NULL;

-- The size the customer wants instead, for SIZE_EXCHANGE reports.
ALTER TABLE order_issue_items
    ADD COLUMN exchange_variant_id        BIGINT      NULL,
    ADD COLUMN exchange_variant_public_id CHAR(36)    NULL,
    ADD COLUMN exchange_sku               VARCHAR(40) NULL,
    ADD COLUMN exchange_variant_name      VARCHAR(80) NULL,
    ADD CONSTRAINT fk_order_issue_items_exchange_variant FOREIGN KEY (exchange_variant_id)
        REFERENCES product_variants (id);

ALTER TABLE order_issues
    DROP CHECK ck_order_issues_type,
    DROP CHECK ck_order_issues_status;
ALTER TABLE order_issues
    ADD CONSTRAINT ck_order_issues_type CHECK (type IN ('DAMAGED', 'WRONG_ITEM', 'MISSING_ITEM', 'SIZE_EXCHANGE')),
    ADD CONSTRAINT ck_order_issues_status CHECK (status IN ('OPEN', 'REFUND_APPROVED', 'RESHIP_APPROVED',
        'EXCHANGE_APPROVED', 'REJECTED'));

-- An exchange parcel sends another variant of the ordered product. These columns hold that variant;
-- they are empty when the parcel sends the ordered variant itself.
ALTER TABLE shipment_items
    ADD COLUMN variant_id    BIGINT      NULL,
    ADD COLUMN sku           VARCHAR(40) NULL,
    ADD COLUMN variant_name  VARCHAR(80) NULL,
    ADD COLUMN net_weight_g  INT         NULL,
    ADD CONSTRAINT fk_shipment_items_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    ADD CONSTRAINT ck_shipment_items_exchange CHECK ((variant_id IS NULL AND sku IS NULL AND variant_name IS NULL
        AND net_weight_g IS NULL) OR (variant_id IS NOT NULL AND sku IS NOT NULL AND variant_name IS NOT NULL
        AND net_weight_g > 0));
