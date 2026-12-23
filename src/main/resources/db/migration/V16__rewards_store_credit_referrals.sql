-- Phase 18: loyalty points, store credit and referrals. Every rule lives in rewards_settings and starts switched off;
-- staff fill it in from the admin panel.

CREATE TABLE rewards_settings
(
    id                        BIGINT       NOT NULL,
    points_enabled            BOOLEAN      NOT NULL,
    earn_points_per_dollar    INT          NOT NULL COMMENT 'Points per USD 1 of goods paid, after discounts',
    redeem_points_per_dollar  INT          NOT NULL COMMENT 'Points worth USD 1 at checkout',
    min_redeem_points         INT          NOT NULL,
    max_redeem_percent        INT          NOT NULL COMMENT 'Most of an order total points may pay',
    expire_after_inactive_days INT         NULL COMMENT 'Points lapse after this many days without earning or using; NULL = never',
    store_credit_enabled      BOOLEAN      NOT NULL,
    referral_enabled          BOOLEAN      NOT NULL,
    referrer_reward_points    INT          NOT NULL,
    referee_reward_points     INT          NOT NULL,
    referral_min_order_minor  BIGINT       NOT NULL COMMENT 'Goods value the friend''s first order needs, USD minor',
    restore_on_full_refund    BOOLEAN      NOT NULL COMMENT 'Give back points and credit used on a fully refunded order',
    updated_at                DATETIME(6)  NOT NULL,
    updated_by                VARCHAR(64)  NULL,
    version                   BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT ck_rewards_settings_single CHECK (id = 1),
    CONSTRAINT ck_rewards_settings_values CHECK (earn_points_per_dollar BETWEEN 0 AND 1000
        AND redeem_points_per_dollar BETWEEN 1 AND 100000 AND min_redeem_points >= 0
        AND max_redeem_percent BETWEEN 0 AND 100
        AND (expire_after_inactive_days IS NULL OR expire_after_inactive_days >= 1)
        AND referrer_reward_points >= 0 AND referee_reward_points >= 0 AND referral_min_order_minor >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO rewards_settings (id, points_enabled, earn_points_per_dollar, redeem_points_per_dollar, min_redeem_points,
                              max_redeem_percent, expire_after_inactive_days, store_credit_enabled, referral_enabled,
                              referrer_reward_points, referee_reward_points, referral_min_order_minor,
                              restore_on_full_refund, updated_at)
VALUES (1, FALSE, 1, 100, 100, 50, NULL, FALSE, FALSE, 0, 0, 0, TRUE, NOW(6));

CREATE TABLE reward_wallets
(
    user_id              BIGINT      NOT NULL,
    points_balance       BIGINT      NOT NULL DEFAULT 0,
    credit_balance_minor BIGINT      NOT NULL DEFAULT 0 COMMENT 'Store credit, USD minor',
    referral_code        VARCHAR(16) NOT NULL,
    referred_by_user_id  BIGINT      NULL,
    referral_rewarded    BOOLEAN     NOT NULL DEFAULT FALSE,
    last_activity_at     DATETIME(6) NOT NULL,
    created_at           DATETIME(6) NOT NULL,
    updated_at           DATETIME(6) NOT NULL,
    version              BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id),
    CONSTRAINT uk_reward_wallets_code UNIQUE (referral_code),
    CONSTRAINT fk_reward_wallets_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_reward_wallets_referrer FOREIGN KEY (referred_by_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_reward_wallets_balances CHECK (points_balance >= 0 AND credit_balance_minor >= 0),
    INDEX idx_reward_wallets_activity (last_activity_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE reward_transactions
(
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    public_id   CHAR(36)     NOT NULL,
    user_id     BIGINT       NOT NULL,
    kind        VARCHAR(16)  NOT NULL,
    reason      VARCHAR(32)  NOT NULL,
    amount      BIGINT       NOT NULL COMMENT 'Points, or USD minor for STORE_CREDIT; negative when taken',
    balance_after BIGINT     NOT NULL,
    order_id    BIGINT       NULL,
    dedup_key   VARCHAR(100) NULL COMMENT 'Makes event handling and redemptions happen once',
    note        VARCHAR(300) NULL,
    created_by  VARCHAR(64)  NULL,
    created_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_reward_transactions_public_id UNIQUE (public_id),
    CONSTRAINT uk_reward_transactions_dedup UNIQUE (dedup_key),
    CONSTRAINT fk_reward_transactions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_reward_transactions_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT ck_reward_transactions_kind CHECK (kind IN ('POINTS', 'STORE_CREDIT')),
    CONSTRAINT ck_reward_transactions_amount CHECK (amount <> 0 AND balance_after >= 0),
    INDEX idx_reward_transactions_user (user_id, id),
    INDEX idx_reward_transactions_order (order_id, reason)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Points and store credit used on an order count as payment after tax: they lower what PayPal charges.
ALTER TABLE orders
    ADD COLUMN points_redeemed       BIGINT NOT NULL DEFAULT 0 AFTER sales_tax_minor,
    ADD COLUMN points_discount_minor BIGINT NOT NULL DEFAULT 0 AFTER points_redeemed,
    ADD COLUMN store_credit_minor    BIGINT NOT NULL DEFAULT 0 AFTER points_discount_minor,
    DROP CHECK ck_orders_total;
ALTER TABLE orders
    ADD CONSTRAINT ck_orders_rewards CHECK (points_redeemed >= 0 AND points_discount_minor >= 0
        AND store_credit_minor >= 0),
    ADD CONSTRAINT ck_orders_total CHECK (total_minor = items_subtotal_minor - item_discount_minor - combo_discount_minor
        - coupon_discount_minor + shipping_fee_minor + packaging_fee_minor + import_duties_minor + customs_fees_minor
        + sales_tax_minor - points_discount_minor - store_credit_minor);
