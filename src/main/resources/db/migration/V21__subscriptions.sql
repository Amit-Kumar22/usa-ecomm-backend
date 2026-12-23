-- Phase 23: subscription boxes. Customers subscribe to a plan; on each box date the items go into their cart with a
-- personal coupon for the plan's discount, and they are asked to pay. Nothing is charged automatically.

CREATE TABLE subscription_settings
(
    id                      BIGINT      NOT NULL,
    enabled                 BOOLEAN     NOT NULL,
    pay_within_days         INT         NOT NULL COMMENT 'How long a box coupon works',
    max_active_per_customer INT         NOT NULL,
    updated_at              DATETIME(6) NOT NULL,
    updated_by              VARCHAR(64) NULL,
    version                 BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT ck_subscription_settings_single CHECK (id = 1),
    CONSTRAINT ck_subscription_settings_values CHECK (pay_within_days BETWEEN 1 AND 60
        AND max_active_per_customer BETWEEN 1 AND 20)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO subscription_settings (id, enabled, pay_within_days, max_active_per_customer, updated_at)
VALUES (1, FALSE, 7, 3, NOW(6));

CREATE TABLE subscription_plans
(
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    public_id        CHAR(36)      NOT NULL,
    name             VARCHAR(120)  NOT NULL,
    slug             VARCHAR(140)  NOT NULL,
    description      VARCHAR(2000) NULL,
    image_url        VARCHAR(500)  NULL,
    interval_days    INT           NOT NULL,
    discount_percent DECIMAL(5, 2) NOT NULL,
    active           BOOLEAN       NOT NULL,
    created_at       DATETIME(6)   NOT NULL,
    updated_at       DATETIME(6)   NOT NULL,
    created_by       VARCHAR(64)   NULL,
    updated_by       VARCHAR(64)   NULL,
    version          BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_subscription_plans_public_id UNIQUE (public_id),
    CONSTRAINT uk_subscription_plans_slug UNIQUE (slug),
    CONSTRAINT ck_subscription_plans_values CHECK (interval_days BETWEEN 7 AND 365
        AND discount_percent BETWEEN 0 AND 90)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE subscription_plan_items
(
    plan_id    BIGINT NOT NULL,
    variant_id BIGINT NOT NULL,
    quantity   INT    NOT NULL,
    PRIMARY KEY (plan_id, variant_id),
    CONSTRAINT fk_subscription_plan_items_plan FOREIGN KEY (plan_id) REFERENCES subscription_plans (id),
    CONSTRAINT fk_subscription_plan_items_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_subscription_plan_items_quantity CHECK (quantity BETWEEN 1 AND 99)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE subscriptions
(
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    public_id    CHAR(36)    NOT NULL,
    user_id      BIGINT      NOT NULL,
    plan_id      BIGINT      NOT NULL,
    status       VARCHAR(16) NOT NULL,
    next_box_on  DATE        NOT NULL,
    boxes        INT         NOT NULL DEFAULT 0,
    cancelled_at DATETIME(6) NULL,
    created_at   DATETIME(6) NOT NULL,
    updated_at   DATETIME(6) NOT NULL,
    created_by   VARCHAR(64) NULL,
    updated_by   VARCHAR(64) NULL,
    version      BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_subscriptions_public_id UNIQUE (public_id),
    CONSTRAINT fk_subscriptions_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_subscriptions_plan FOREIGN KEY (plan_id) REFERENCES subscription_plans (id),
    CONSTRAINT ck_subscriptions_status CHECK (status IN ('ACTIVE', 'PAUSED', 'CANCELLED')),
    INDEX idx_subscriptions_due (status, next_box_on),
    INDEX idx_subscriptions_user (user_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE subscription_boxes
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)    NOT NULL,
    subscription_id BIGINT      NOT NULL,
    box_number      INT         NOT NULL,
    due_on          DATE        NOT NULL,
    coupon_id       BIGINT      NULL,
    items_added     INT         NOT NULL,
    items_missing   INT         NOT NULL,
    created_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_subscription_boxes_public_id UNIQUE (public_id),
    CONSTRAINT uk_subscription_boxes_number UNIQUE (subscription_id, box_number),
    CONSTRAINT uk_subscription_boxes_coupon UNIQUE (coupon_id),
    CONSTRAINT fk_subscription_boxes_subscription FOREIGN KEY (subscription_id) REFERENCES subscriptions (id),
    CONSTRAINT fk_subscription_boxes_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
