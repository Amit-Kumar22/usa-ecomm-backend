-- Phase 22: customer segments. A segment is a set of rules over customers' paid orders and profile; members are
-- worked out when asked, never stored. A coupon linked to segments works only for their members.

CREATE TABLE customer_segments
(
    id                   BIGINT        NOT NULL AUTO_INCREMENT,
    public_id            CHAR(36)      NOT NULL,
    name                 VARCHAR(80)   NOT NULL,
    description          VARCHAR(500)  NULL,
    min_orders           INT           NULL,
    max_orders           INT           NULL,
    min_spend_minor      BIGINT        NULL,
    max_spend_minor      BIGINT        NULL,
    ordered_within_days  INT           NULL COMMENT 'Last paid order at most this many days ago',
    not_ordered_for_days INT           NULL COMMENT 'No paid order for at least this many days',
    joined_within_days   INT           NULL,
    states               VARCHAR(200)  NULL COMMENT 'Comma-separated US state codes shipped to',
    marketing_opt_in     BOOLEAN       NULL COMMENT 'NULL = either',
    created_at           DATETIME(6)   NOT NULL,
    updated_at           DATETIME(6)   NOT NULL,
    created_by           VARCHAR(64)   NULL,
    updated_by           VARCHAR(64)   NULL,
    version              BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_customer_segments_public_id UNIQUE (public_id),
    CONSTRAINT uk_customer_segments_name UNIQUE (name),
    CONSTRAINT ck_customer_segments_values CHECK ((min_orders IS NULL OR min_orders >= 0)
        AND (max_orders IS NULL OR max_orders >= 0) AND (min_spend_minor IS NULL OR min_spend_minor >= 0)
        AND (max_spend_minor IS NULL OR max_spend_minor >= 0) AND (ordered_within_days IS NULL OR ordered_within_days >= 1)
        AND (not_ordered_for_days IS NULL OR not_ordered_for_days >= 1)
        AND (joined_within_days IS NULL OR joined_within_days >= 1))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE segment_coupons
(
    segment_id BIGINT NOT NULL,
    coupon_id  BIGINT NOT NULL,
    PRIMARY KEY (segment_id, coupon_id),
    CONSTRAINT fk_segment_coupons_segment FOREIGN KEY (segment_id) REFERENCES customer_segments (id),
    CONSTRAINT fk_segment_coupons_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (id),
    INDEX idx_segment_coupons_coupon (coupon_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
