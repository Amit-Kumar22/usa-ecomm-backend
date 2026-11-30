-- Phase 5: carts, wishlists, coupons, shipping rates, import duties, sales tax and orders.
-- Money columns are BIGINT minor units. No rates are seeded: an admin configures them.

-- ---------------------------------------------------------------------------------------------
-- Carts: one per user, or one per guest token (only its HMAC is stored).
-- ---------------------------------------------------------------------------------------------
CREATE TABLE carts
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    user_id          BIGINT       NULL,
    token_hash       CHAR(64)     NULL COMMENT 'HMAC-SHA256 of the guest cart token',
    last_activity_at DATETIME(6)  NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_carts_public_id UNIQUE (public_id),
    CONSTRAINT uk_carts_user UNIQUE (user_id),
    CONSTRAINT uk_carts_token UNIQUE (token_hash),
    CONSTRAINT fk_carts_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_carts_owner CHECK ((user_id IS NULL) <> (token_hash IS NULL)),
    INDEX idx_carts_activity (last_activity_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE cart_items
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    cart_id         BIGINT       NOT NULL,
    variant_id      BIGINT       NOT NULL,
    quantity        INT          NOT NULL,
    accepted_price_amount_minor BIGINT NOT NULL COMMENT 'Unit price the shopper last saw and accepted',
    accepted_price_currency     CHAR(3) NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_cart_items_public_id UNIQUE (public_id),
    CONSTRAINT uk_cart_items_variant UNIQUE (cart_id, variant_id),
    CONSTRAINT fk_cart_items_cart FOREIGN KEY (cart_id) REFERENCES carts (id) ON DELETE CASCADE,
    CONSTRAINT fk_cart_items_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_cart_items_quantity CHECK (quantity > 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE wishlist_items
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    user_id         BIGINT       NOT NULL,
    product_id      BIGINT       NOT NULL,
    added_at        DATETIME(6)  NOT NULL,
    deleted_at      DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_wishlist_items_public_id UNIQUE (public_id),
    CONSTRAINT uk_wishlist_items_product UNIQUE (user_id, product_id),
    CONSTRAINT fk_wishlist_items_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_wishlist_items_product FOREIGN KEY (product_id) REFERENCES products (id),
    INDEX idx_wishlist_items_user (user_id, deleted_at, added_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;


-- ---------------------------------------------------------------------------------------------
-- Coupons. Restrictions match a product, or a category including its sub-categories.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE coupons
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    code            VARCHAR(32)  NOT NULL,
    description     VARCHAR(255) NULL,
    type            VARCHAR(16)  NOT NULL,
    percent_off     DECIMAL(5, 2) NULL,
    amount_off_minor      BIGINT NULL,
    min_order_value_minor BIGINT NOT NULL DEFAULT 0,
    max_discount_minor    BIGINT NULL,
    currency        CHAR(3)      NOT NULL DEFAULT 'USD',
    valid_from      DATETIME(6)  NULL,
    valid_to        DATETIME(6)  NULL,
    usage_limit_total    INT     NULL,
    usage_limit_per_user INT     NULL,
    first_order_only     BOOLEAN NOT NULL DEFAULT FALSE,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    deleted_at      DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_coupons_public_id UNIQUE (public_id),
    CONSTRAINT uk_coupons_code UNIQUE (code),
    CONSTRAINT ck_coupons_value CHECK (
        (type = 'PERCENTAGE' AND percent_off IS NOT NULL AND percent_off > 0 AND percent_off <= 100 AND amount_off_minor IS NULL)
        OR (type = 'FLAT' AND amount_off_minor IS NOT NULL AND amount_off_minor > 0 AND percent_off IS NULL)),
    CONSTRAINT ck_coupons_amounts CHECK (min_order_value_minor >= 0 AND (max_discount_minor IS NULL OR max_discount_minor > 0)),
    CONSTRAINT ck_coupons_dates CHECK (valid_from IS NULL OR valid_to IS NULL OR valid_from < valid_to),
    CONSTRAINT ck_coupons_limits CHECK ((usage_limit_total IS NULL OR usage_limit_total > 0)
        AND (usage_limit_per_user IS NULL OR usage_limit_per_user > 0))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE coupon_categories
(
    coupon_id   BIGINT NOT NULL,
    category_id  BIGINT NOT NULL,
    PRIMARY KEY (coupon_id, category_id),
    CONSTRAINT fk_coupon_categories_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (id),
    CONSTRAINT fk_coupon_categories_category FOREIGN KEY (category_id) REFERENCES categories (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE coupon_products
(
    coupon_id   BIGINT NOT NULL,
    product_id   BIGINT NOT NULL,
    PRIMARY KEY (coupon_id, product_id),
    CONSTRAINT fk_coupon_products_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (id),
    CONSTRAINT fk_coupon_products_product FOREIGN KEY (product_id) REFERENCES products (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;


-- ---------------------------------------------------------------------------------------------
-- Shipping rate table. A US state belongs to at most one zone. A slab covers weights up to and
-- including up_to_weight_g, so slabs can never overlap or leave gaps.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE shipping_zones
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    code            VARCHAR(32)  NOT NULL,
    name            VARCHAR(120) NOT NULL,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_shipping_zones_public_id UNIQUE (public_id),
    CONSTRAINT uk_shipping_zones_code UNIQUE (code)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE shipping_zone_states
(
    state_code CHAR(2) NOT NULL,
    zone_id    BIGINT  NOT NULL,
    PRIMARY KEY (state_code),
    CONSTRAINT fk_shipping_zone_states_state FOREIGN KEY (state_code) REFERENCES us_states (code),
    CONSTRAINT fk_shipping_zone_states_zone FOREIGN KEY (zone_id) REFERENCES shipping_zones (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE shipping_rates
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    zone_id         BIGINT       NOT NULL,
    service_level   VARCHAR(16)  NOT NULL,
    up_to_weight_g  INT          NOT NULL,
    price_amount_minor BIGINT    NOT NULL,
    price_currency  CHAR(3)      NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_shipping_rates_public_id UNIQUE (public_id),
    CONSTRAINT uk_shipping_rates_slab UNIQUE (zone_id, service_level, up_to_weight_g),
    CONSTRAINT fk_shipping_rates_zone FOREIGN KEY (zone_id) REFERENCES shipping_zones (id),
    CONSTRAINT ck_shipping_rates_level CHECK (service_level IN ('STANDARD', 'EXPRESS')),
    CONSTRAINT ck_shipping_rates_values CHECK (up_to_weight_g > 0 AND price_amount_minor >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;


-- ---------------------------------------------------------------------------------------------
-- US import duties (longest matching HS code wins), the customs processing fee and sales tax.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE duty_rates
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    hs_code         VARCHAR(10)  NOT NULL COMMENT 'Digits only: 4, 6, 8 or 10',
    rate_percent    DECIMAL(7, 4) NOT NULL COMMENT 'Total duty including any additional tariffs',
    description     VARCHAR(255) NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_duty_rates_public_id UNIQUE (public_id),
    CONSTRAINT uk_duty_rates_hs_code UNIQUE (hs_code),
    CONSTRAINT ck_duty_rates_hs_code CHECK (REGEXP_LIKE(hs_code, '^[0-9]{4}([0-9]{2}){0,3}$')),
    CONSTRAINT ck_duty_rates_rate CHECK (rate_percent >= 0 AND rate_percent <= 500)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE customs_fee_settings
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    singleton       INT          NOT NULL DEFAULT 1,
    fee_amount_minor BIGINT      NOT NULL COMMENT 'Customs processing and brokerage, per order',
    fee_currency    CHAR(3)      NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_customs_fee_settings_public_id UNIQUE (public_id),
    CONSTRAINT uk_customs_fee_settings_singleton UNIQUE (singleton),
    CONSTRAINT ck_customs_fee_settings CHECK (singleton = 1 AND fee_amount_minor >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE sales_tax_rules
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    state_code      CHAR(2)      NOT NULL,
    rate_percent    DECIMAL(7, 4) NOT NULL,
    shipping_taxable BOOLEAN     NOT NULL COMMENT 'Tax shipping and packaging too',
    duties_taxable  BOOLEAN      NOT NULL COMMENT 'Tax duties and customs fees too',
    enabled         BOOLEAN      NOT NULL COMMENT 'Only where the business is registered',
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_sales_tax_rules_public_id UNIQUE (public_id),
    CONSTRAINT uk_sales_tax_rules_state UNIQUE (state_code),
    CONSTRAINT fk_sales_tax_rules_state FOREIGN KEY (state_code) REFERENCES us_states (code),
    CONSTRAINT ck_sales_tax_rules_rate CHECK (rate_percent >= 0 AND rate_percent <= 30)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;


-- ---------------------------------------------------------------------------------------------
-- Orders: everything the customer agreed to is copied here and never recalculated.
-- Shipped DDP: duties are part of the total. Orders are never deleted.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE orders
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    order_number    VARCHAR(32)  NOT NULL,
    user_id         BIGINT       NOT NULL,
    status          VARCHAR(24)  NOT NULL,
    currency        CHAR(3)      NOT NULL,
    items_subtotal_minor  BIGINT NOT NULL,
    item_discount_minor   BIGINT NOT NULL,
    coupon_discount_minor BIGINT NOT NULL,
    shipping_fee_minor    BIGINT NOT NULL,
    packaging_fee_minor   BIGINT NOT NULL,
    import_duties_minor   BIGINT NOT NULL,
    customs_fees_minor    BIGINT NOT NULL,
    sales_tax_minor       BIGINT NOT NULL,
    total_minor           BIGINT NOT NULL,
    free_shipping_applied BOOLEAN NOT NULL,
    coupon_id       BIGINT       NULL,
    coupon_code     VARCHAR(32)  NULL,
    incoterm        CHAR(3)      NOT NULL,
    service_level   VARCHAR(16)  NOT NULL,
    shipping_provider VARCHAR(32) NOT NULL,
    shipping_zone   VARCHAR(32)  NULL,
    delivery_min_business_days INT NOT NULL,
    delivery_max_business_days INT NOT NULL,
    items_weight_g  INT          NOT NULL,
    box_weight_g    INT          NOT NULL,
    volumetric_weight_g INT      NOT NULL,
    chargeable_weight_g INT      NOT NULL,
    ship_full_name  VARCHAR(120) NOT NULL,
    ship_phone      VARCHAR(16)  NOT NULL,
    ship_line1      VARCHAR(100) NOT NULL,
    ship_line2      VARCHAR(100) NULL,
    ship_city       VARCHAR(64)  NOT NULL,
    ship_state_code CHAR(2)      NOT NULL,
    ship_zip        VARCHAR(10)  NOT NULL,
    ship_country_code CHAR(2)    NOT NULL,
    payment_expires_at DATETIME(6) NOT NULL,
    expired_at      DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_orders_public_id UNIQUE (public_id),
    CONSTRAINT uk_orders_number UNIQUE (order_number),
    CONSTRAINT fk_orders_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_orders_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (id),
    CONSTRAINT ck_orders_status CHECK (status IN ('PENDING_PAYMENT', 'EXPIRED')),
    CONSTRAINT ck_orders_amounts CHECK (items_subtotal_minor >= 0
        AND item_discount_minor >= 0
        AND coupon_discount_minor >= 0
        AND shipping_fee_minor >= 0
        AND packaging_fee_minor >= 0
        AND import_duties_minor >= 0
        AND customs_fees_minor >= 0
        AND sales_tax_minor >= 0 AND total_minor > 0),
    CONSTRAINT ck_orders_total CHECK (total_minor = items_subtotal_minor - item_discount_minor - coupon_discount_minor
        + shipping_fee_minor + packaging_fee_minor + import_duties_minor + customs_fees_minor + sales_tax_minor),
    INDEX idx_orders_user (user_id, status, created_at),
    INDEX idx_orders_expiry (status, payment_expires_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE order_items
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    order_id        BIGINT       NOT NULL,
    variant_id      BIGINT       NOT NULL,
    variant_public_id CHAR(36)   NOT NULL,
    product_public_id CHAR(36)   NOT NULL,
    sku             VARCHAR(40)  NOT NULL,
    product_name    VARCHAR(160) NOT NULL,
    variant_name    VARCHAR(80)  NOT NULL,
    hs_code         VARCHAR(10)  NOT NULL,
    country_of_origin CHAR(2)    NOT NULL,
    quantity        INT          NOT NULL,
    regular_unit_price_minor BIGINT NOT NULL,
    unit_price_minor         BIGINT NOT NULL,
    coupon_discount_minor    BIGINT NOT NULL,
    net_amount_minor         BIGINT NOT NULL COMMENT 'unit price x quantity - coupon discount',
    duty_rate_percent DECIMAL(7, 4) NOT NULL,
    import_duty_minor        BIGINT NOT NULL,
    shipping_weight_g INT        NOT NULL COMMENT 'Per unit',
    length_mm       INT          NULL,
    width_mm        INT          NULL,
    height_mm       INT          NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_order_items_public_id UNIQUE (public_id),
    CONSTRAINT uk_order_items_variant UNIQUE (order_id, variant_id),
    CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_order_items_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_order_items_amounts CHECK (quantity > 0 AND unit_price_minor >= 0 AND regular_unit_price_minor >= unit_price_minor
        AND coupon_discount_minor >= 0 AND import_duty_minor >= 0 AND net_amount_minor >= 0
        AND net_amount_minor = unit_price_minor * quantity - coupon_discount_minor)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE coupon_redemptions
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    coupon_id       BIGINT       NOT NULL,
    user_id         BIGINT       NOT NULL,
    order_id        BIGINT       NOT NULL,
    discount_minor  BIGINT       NOT NULL,
    released_at     DATETIME(6)  NULL COMMENT 'Set when the unpaid order expires; no longer counts as used',
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_coupon_redemptions_public_id UNIQUE (public_id),
    CONSTRAINT uk_coupon_redemptions_order UNIQUE (order_id),
    CONSTRAINT fk_coupon_redemptions_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (id),
    CONSTRAINT fk_coupon_redemptions_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_coupon_redemptions_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT ck_coupon_redemptions_discount CHECK (discount_minor >= 0),
    INDEX idx_coupon_redemptions_usage (coupon_id, released_at, user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO document_sequences (name, next_value)
VALUES ('ORDER', 0);
