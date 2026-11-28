-- Phase 3: catalog (categories, products, variants, images, collections, banners), media assets,
-- and the inventory foundation that stock status is computed from.

-- ---------------------------------------------------------------------------------------------
-- Media assets: every uploaded file. Other tables reference the asset (and therefore its storage
-- key); public URLs are built at read time from the configured CDN base URL.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE media_assets
(
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    public_id         CHAR(36)     NOT NULL,
    storage_key       VARCHAR(255) NOT NULL,
    content_type      VARCHAR(64)  NOT NULL,
    size_bytes        BIGINT       NOT NULL,
    original_filename VARCHAR(255) NULL,
    status            VARCHAR(16)  NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    created_by        VARCHAR(64)  NULL,
    updated_by        VARCHAR(64)  NULL,
    version           BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_media_assets_public_id UNIQUE (public_id),
    CONSTRAINT uk_media_assets_storage_key UNIQUE (storage_key),
    CONSTRAINT ck_media_assets_status CHECK (status IN ('PENDING', 'READY')),
    CONSTRAINT ck_media_assets_type CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    INDEX idx_media_assets_status_created (status, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Categories (tree)
-- ---------------------------------------------------------------------------------------------
CREATE TABLE categories
(
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    public_id      CHAR(36)     NOT NULL,
    parent_id      BIGINT       NULL,
    slug           VARCHAR(100) NOT NULL,
    name           VARCHAR(120) NOT NULL,
    description    TEXT         NULL,
    image_asset_id BIGINT       NULL,
    sort_order     INT          NOT NULL DEFAULT 0,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    deleted_at     DATETIME(6)  NULL,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    created_by     VARCHAR(64)  NULL,
    updated_by     VARCHAR(64)  NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_categories_public_id UNIQUE (public_id),
    CONSTRAINT uk_categories_slug UNIQUE (slug),
    CONSTRAINT fk_categories_parent FOREIGN KEY (parent_id) REFERENCES categories (id),
    CONSTRAINT fk_categories_image FOREIGN KEY (image_asset_id) REFERENCES media_assets (id),
    INDEX idx_categories_parent (parent_id, sort_order)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Products. Nutrition values follow the US FDA Nutrition Facts panel; masses are stored in
-- milligrams (INT) so 1.5 g fat = 1500. search_tags mirrors product_tags for the FULLTEXT index.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE products
(
    id                     BIGINT       NOT NULL AUTO_INCREMENT,
    public_id              CHAR(36)     NOT NULL,
    slug                   VARCHAR(120) NOT NULL,
    name                   VARCHAR(160) NOT NULL,
    short_description      VARCHAR(500) NULL,
    description            TEXT         NULL,
    origin_place           VARCHAR(120) NULL COMMENT 'e.g. Gaya, Bihar',
    origin_story           TEXT         NULL,
    category_id            BIGINT       NOT NULL,
    brand                  VARCHAR(120) NULL COMMENT 'Brand or home producer',
    veg                    BOOLEAN      NOT NULL DEFAULT TRUE,
    status                 VARCHAR(16)  NOT NULL,
    seo_title              VARCHAR(160) NULL,
    seo_description        VARCHAR(320) NULL,
    ingredients            TEXT         NULL,
    serving_size           VARCHAR(64)  NULL COMMENT 'e.g. 2 pieces (30 g)',
    servings_per_container VARCHAR(32)  NULL COMMENT 'e.g. About 8',
    calories_kcal          INT          NULL,
    total_fat_mg           INT          NULL,
    saturated_fat_mg       INT          NULL,
    trans_fat_mg           INT          NULL,
    cholesterol_mg         INT          NULL,
    sodium_mg              INT          NULL,
    total_carbohydrate_mg  INT          NULL,
    dietary_fiber_mg       INT          NULL,
    total_sugars_mg        INT          NULL,
    added_sugars_mg        INT          NULL,
    protein_mg             INT          NULL,
    shelf_life_days        INT          NULL,
    storage_instructions   VARCHAR(500) NULL,
    country_of_origin      CHAR(2)      NOT NULL DEFAULT 'IN',
    hs_code                VARCHAR(10)  NULL COMMENT 'Harmonized System code, digits only',
    fragile                BOOLEAN      NOT NULL DEFAULT FALSE,
    popularity_score       INT          NOT NULL DEFAULT 0,
    search_tags            VARCHAR(1000) NOT NULL DEFAULT '',
    published_at           DATETIME(6)  NULL,
    deleted_at             DATETIME(6)  NULL,
    created_at             DATETIME(6)  NOT NULL,
    updated_at             DATETIME(6)  NOT NULL,
    created_by             VARCHAR(64)  NULL,
    updated_by             VARCHAR(64)  NULL,
    version                BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_products_public_id UNIQUE (public_id),
    CONSTRAINT uk_products_slug UNIQUE (slug),
    CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories (id),
    CONSTRAINT ck_products_status CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED')),
    CONSTRAINT ck_products_hs_code CHECK (hs_code IS NULL OR REGEXP_LIKE(hs_code, '^[0-9]{6}([0-9]{2}){0,2}$')),
    CONSTRAINT ck_products_nutrition CHECK (
        COALESCE(calories_kcal, 0) >= 0 AND COALESCE(total_fat_mg, 0) >= 0 AND COALESCE(saturated_fat_mg, 0) >= 0
            AND COALESCE(trans_fat_mg, 0) >= 0 AND COALESCE(cholesterol_mg, 0) >= 0 AND COALESCE(sodium_mg, 0) >= 0
            AND COALESCE(total_carbohydrate_mg, 0) >= 0 AND COALESCE(dietary_fiber_mg, 0) >= 0
            AND COALESCE(total_sugars_mg, 0) >= 0 AND COALESCE(added_sugars_mg, 0) >= 0 AND COALESCE(protein_mg, 0) >= 0),
    INDEX idx_products_listing (status, deleted_at, category_id),
    INDEX idx_products_popularity (status, popularity_score),
    INDEX idx_products_published (status, published_at),
    FULLTEXT INDEX ft_products_search (name, short_description, description, search_tags)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE product_tags
(
    product_id BIGINT      NOT NULL,
    tag        VARCHAR(40) NOT NULL,
    PRIMARY KEY (product_id, tag),
    CONSTRAINT fk_product_tags_product FOREIGN KEY (product_id) REFERENCES products (id),
    INDEX idx_product_tags_tag (tag)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- FDA major food allergens (FALCPA + FASTER Act).
CREATE TABLE product_allergens
(
    product_id BIGINT      NOT NULL,
    allergen   VARCHAR(32) NOT NULL,
    PRIMARY KEY (product_id, allergen),
    CONSTRAINT fk_product_allergens_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT ck_product_allergens_value CHECK (allergen IN
        ('MILK', 'EGG', 'FISH', 'CRUSTACEAN_SHELLFISH', 'TREE_NUTS', 'PEANUTS', 'WHEAT', 'SOY', 'SESAME'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Variants / SKUs. Selling price in USD minor units; cost price in INR minor units (admin only).
-- ---------------------------------------------------------------------------------------------
CREATE TABLE product_variants
(
    id                         BIGINT      NOT NULL AUTO_INCREMENT,
    public_id                  CHAR(36)    NOT NULL,
    product_id                 BIGINT      NOT NULL,
    sku                        VARCHAR(40) NOT NULL,
    name                       VARCHAR(80) NOT NULL COMMENT 'e.g. 500 g',
    net_weight_g               INT         NOT NULL,
    shipping_weight_g          INT         NOT NULL,
    length_mm                  INT         NULL,
    width_mm                   INT         NULL,
    height_mm                  INT         NULL,
    price_amount_minor         BIGINT      NOT NULL,
    price_currency             CHAR(3)     NOT NULL,
    compare_at_amount_minor    BIGINT      NULL,
    compare_at_currency        CHAR(3)     NULL,
    cost_amount_minor          BIGINT      NULL,
    cost_currency              CHAR(3)     NULL,
    barcode                    VARCHAR(32) NULL,
    max_qty_per_order          INT         NOT NULL DEFAULT 10,
    sort_order                 INT         NOT NULL DEFAULT 0,
    active                     BOOLEAN     NOT NULL DEFAULT TRUE,
    deleted_at                 DATETIME(6) NULL,
    created_at                 DATETIME(6) NOT NULL,
    updated_at                 DATETIME(6) NOT NULL,
    created_by                 VARCHAR(64) NULL,
    updated_by                 VARCHAR(64) NULL,
    version                    BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_product_variants_public_id UNIQUE (public_id),
    CONSTRAINT uk_product_variants_sku UNIQUE (sku),
    CONSTRAINT uk_product_variants_barcode UNIQUE (barcode),
    CONSTRAINT fk_product_variants_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT ck_product_variants_price CHECK (price_amount_minor > 0 AND price_currency = 'USD'),
    CONSTRAINT ck_product_variants_compare_at CHECK (compare_at_amount_minor IS NULL
        OR (compare_at_amount_minor > price_amount_minor AND compare_at_currency = 'USD')),
    CONSTRAINT ck_product_variants_cost CHECK (cost_amount_minor IS NULL
        OR (cost_amount_minor >= 0 AND cost_currency = 'INR')),
    CONSTRAINT ck_product_variants_weights CHECK (net_weight_g > 0 AND shipping_weight_g >= net_weight_g),
    CONSTRAINT ck_product_variants_dimensions CHECK (COALESCE(length_mm, 1) > 0 AND COALESCE(width_mm, 1) > 0
        AND COALESCE(height_mm, 1) > 0),
    CONSTRAINT ck_product_variants_max_qty CHECK (max_qty_per_order BETWEEN 1 AND 99),
    INDEX idx_product_variants_product (product_id, active, deleted_at),
    INDEX idx_product_variants_price (price_amount_minor)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE product_images
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    public_id  CHAR(36)     NOT NULL,
    product_id BIGINT       NOT NULL,
    variant_id BIGINT       NULL COMMENT 'NULL = product-level image',
    asset_id   BIGINT       NOT NULL,
    alt_text   VARCHAR(255) NOT NULL,
    sort_order INT          NOT NULL DEFAULT 0,
    deleted_at DATETIME(6)  NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    created_by VARCHAR(64)  NULL,
    updated_by VARCHAR(64)  NULL,
    version    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_product_images_public_id UNIQUE (public_id),
    CONSTRAINT fk_product_images_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_product_images_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT fk_product_images_asset FOREIGN KEY (asset_id) REFERENCES media_assets (id),
    INDEX idx_product_images_product (product_id, deleted_at, sort_order)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Collections with manual ordering
-- ---------------------------------------------------------------------------------------------
CREATE TABLE collections
(
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    public_id      CHAR(36)     NOT NULL,
    slug           VARCHAR(100) NOT NULL,
    name           VARCHAR(120) NOT NULL,
    description    TEXT         NULL,
    image_asset_id BIGINT       NULL,
    show_on_home   BOOLEAN      NOT NULL DEFAULT FALSE,
    sort_order     INT          NOT NULL DEFAULT 0,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    deleted_at     DATETIME(6)  NULL,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    created_by     VARCHAR(64)  NULL,
    updated_by     VARCHAR(64)  NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_collections_public_id UNIQUE (public_id),
    CONSTRAINT uk_collections_slug UNIQUE (slug),
    CONSTRAINT fk_collections_image FOREIGN KEY (image_asset_id) REFERENCES media_assets (id),
    INDEX idx_collections_home (active, show_on_home, sort_order)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE collection_products
(
    collection_id BIGINT NOT NULL,
    position      INT    NOT NULL,
    product_id    BIGINT NOT NULL,
    PRIMARY KEY (collection_id, position),
    CONSTRAINT fk_collection_products_collection FOREIGN KEY (collection_id) REFERENCES collections (id),
    CONSTRAINT fk_collection_products_product FOREIGN KEY (product_id) REFERENCES products (id),
    INDEX idx_collection_products_product (product_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Home-screen banners
-- ---------------------------------------------------------------------------------------------
CREATE TABLE banners
(
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    public_id      CHAR(36)     NOT NULL,
    title          VARCHAR(120) NOT NULL,
    subtitle       VARCHAR(255) NULL,
    image_asset_id BIGINT       NOT NULL,
    placement      VARCHAR(32)  NOT NULL,
    link_type      VARCHAR(16)  NOT NULL,
    link_target    VARCHAR(512) NULL,
    sort_order     INT          NOT NULL DEFAULT 0,
    starts_at      DATETIME(6)  NULL,
    ends_at        DATETIME(6)  NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    deleted_at     DATETIME(6)  NULL,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    created_by     VARCHAR(64)  NULL,
    updated_by     VARCHAR(64)  NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_banners_public_id UNIQUE (public_id),
    CONSTRAINT fk_banners_image FOREIGN KEY (image_asset_id) REFERENCES media_assets (id),
    CONSTRAINT ck_banners_placement CHECK (placement IN ('HOME_HERO', 'HOME_STRIP')),
    CONSTRAINT ck_banners_link_type CHECK (link_type IN ('NONE', 'PRODUCT', 'CATEGORY', 'COLLECTION', 'URL')),
    CONSTRAINT ck_banners_window CHECK (starts_at IS NULL OR ends_at IS NULL OR ends_at > starts_at),
    INDEX idx_banners_live (placement, active, deleted_at, sort_order)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Inventory foundation. Warehouses are generic so a US fulfilment hub can be added later; the
-- origin warehouse in Bihar is seeded. Stock levels are per warehouse and variant; movements and
-- reservations build on this table in the inventory phase.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE warehouses
(
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    public_id    CHAR(36)     NOT NULL,
    code         VARCHAR(32)  NOT NULL,
    name         VARCHAR(120) NOT NULL,
    type         VARCHAR(16)  NOT NULL,
    country_code CHAR(2)      NOT NULL,
    region       VARCHAR(64)  NULL,
    city         VARCHAR(64)  NULL,
    time_zone    VARCHAR(40)  NOT NULL,
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    created_by   VARCHAR(64)  NULL,
    updated_by   VARCHAR(64)  NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_warehouses_public_id UNIQUE (public_id),
    CONSTRAINT uk_warehouses_code UNIQUE (code),
    CONSTRAINT ck_warehouses_type CHECK (type IN ('ORIGIN', 'FULFILMENT'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO warehouses (public_id, code, name, type, country_code, region, city, time_zone, active,
                        created_at, updated_at, created_by, updated_by)
VALUES (UUID(), 'IN-BR-PAT-01', 'Origin warehouse, Patna', 'ORIGIN', 'IN', 'Bihar', 'Patna', 'Asia/Kolkata', TRUE,
        UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 'system', 'system');

CREATE TABLE inventory_levels
(
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    public_id           CHAR(36)    NOT NULL,
    warehouse_id        BIGINT      NOT NULL,
    variant_id          BIGINT      NOT NULL,
    on_hand             INT         NOT NULL DEFAULT 0,
    reserved            INT         NOT NULL DEFAULT 0,
    low_stock_threshold INT         NOT NULL DEFAULT 5,
    created_at          DATETIME(6) NOT NULL,
    updated_at          DATETIME(6) NOT NULL,
    created_by          VARCHAR(64) NULL,
    updated_by          VARCHAR(64) NULL,
    version             BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_inventory_levels_public_id UNIQUE (public_id),
    CONSTRAINT uk_inventory_levels_warehouse_variant UNIQUE (warehouse_id, variant_id),
    CONSTRAINT fk_inventory_levels_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_inventory_levels_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_inventory_levels_quantities CHECK (on_hand >= 0 AND reserved >= 0 AND reserved <= on_hand
        AND low_stock_threshold >= 0),
    INDEX idx_inventory_levels_variant (variant_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
