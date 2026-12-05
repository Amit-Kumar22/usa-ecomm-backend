-- Phase 8: notification queue (email, push, SMS), in-app inbox, device tokens, preferences, product reviews,
-- back-in-stock alerts and abandoned cart reminders.

-- ---------------------------------------------------------------------------------------------
-- Outgoing messages. One row per message and channel; a job sends due rows and retries failures with
-- exponential backoff. dedup_key makes a repeated business event produce the message only once.
-- content is encrypted (it can hold codes, links and addresses) and cleared once the row is SENT.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE notifications
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    public_id       CHAR(36)     NOT NULL,
    user_id         BIGINT       NULL COMMENT 'NULL for staff alerts sent to configured addresses',
    channel         VARCHAR(8)   NOT NULL,
    template        VARCHAR(40)  NOT NULL,
    category        VARCHAR(16)  NOT NULL,
    recipient       VARCHAR(254) NULL COMMENT 'Email address or phone number; NULL for push (all devices of the user)',
    subject         VARCHAR(255) NULL,
    content         MEDIUMTEXT   NULL COMMENT 'Encrypted; cleared after sending',
    dedup_key       VARCHAR(191) NULL,
    status          VARCHAR(16)  NOT NULL,
    attempts        INT          NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6)  NULL,
    last_error      VARCHAR(500) NULL,
    sent_at         DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NULL,
    updated_by      VARCHAR(64)  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_notifications_public_id UNIQUE (public_id),
    CONSTRAINT uk_notifications_dedup UNIQUE (dedup_key),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_notifications_channel CHECK (channel IN ('EMAIL', 'PUSH', 'SMS')),
    CONSTRAINT ck_notifications_category CHECK (category IN ('TRANSACTIONAL', 'MARKETING', 'STAFF')),
    CONSTRAINT ck_notifications_status CHECK (status IN ('PENDING', 'SENDING', 'SENT', 'FAILED', 'SKIPPED')),
    CONSTRAINT ck_notifications_attempts CHECK (attempts >= 0),
    INDEX idx_notifications_due (status, next_attempt_at),
    INDEX idx_notifications_user (user_id, id),
    INDEX idx_notifications_created (created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- The bell icon in the apps.
CREATE TABLE in_app_notifications
(
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    public_id      CHAR(36)     NOT NULL,
    user_id        BIGINT       NOT NULL,
    template       VARCHAR(40)  NOT NULL,
    title          VARCHAR(160) NOT NULL,
    body           VARCHAR(500) NOT NULL,
    link           VARCHAR(500) NULL COMMENT 'Storefront path, e.g. /account/orders/{id}',
    reference_type VARCHAR(16)  NULL,
    reference_id   CHAR(36)     NULL,
    dedup_key      VARCHAR(191) NULL,
    read_at        DATETIME(6)  NULL,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    created_by     VARCHAR(64)  NULL,
    updated_by     VARCHAR(64)  NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_in_app_notifications_public_id UNIQUE (public_id),
    CONSTRAINT uk_in_app_notifications_dedup UNIQUE (dedup_key),
    CONSTRAINT fk_in_app_notifications_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_in_app_notifications_reference CHECK (reference_type IS NULL
        OR reference_type IN ('ORDER', 'PRODUCT', 'REVIEW', 'ISSUE', 'CART')),
    INDEX idx_in_app_notifications_user (user_id, id),
    INDEX idx_in_app_notifications_unread (user_id, read_at),
    INDEX idx_in_app_notifications_created (created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Firebase Cloud Messaging registration tokens of the Android app. A token belongs to one user at a time.
CREATE TABLE device_tokens
(
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    public_id    CHAR(36)      NOT NULL,
    user_id      BIGINT        NOT NULL,
    token        VARCHAR(1024) NOT NULL,
    token_hash   CHAR(64)      NOT NULL COMMENT 'SHA-256 of token, for the unique index',
    platform     VARCHAR(16)   NOT NULL,
    app_version  VARCHAR(32)   NULL,
    last_seen_at DATETIME(6)   NOT NULL,
    created_at   DATETIME(6)   NOT NULL,
    updated_at   DATETIME(6)   NOT NULL,
    created_by   VARCHAR(64)   NULL,
    updated_by   VARCHAR(64)   NULL,
    version      BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_device_tokens_public_id UNIQUE (public_id),
    CONSTRAINT uk_device_tokens_token UNIQUE (token_hash),
    CONSTRAINT fk_device_tokens_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_device_tokens_platform CHECK (platform IN ('ANDROID', 'IOS', 'WEB')),
    INDEX idx_device_tokens_user (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Push and SMS choices. Marketing email consent stays in users.marketing_opt_in. No row = defaults.
CREATE TABLE notification_preferences
(
    id                 BIGINT      NOT NULL AUTO_INCREMENT,
    public_id          CHAR(36)    NOT NULL,
    user_id            BIGINT      NOT NULL,
    push_order_updates BOOLEAN     NOT NULL DEFAULT TRUE,
    push_marketing     BOOLEAN     NOT NULL DEFAULT FALSE,
    sms_order_updates  BOOLEAN     NOT NULL DEFAULT FALSE,
    sms_consent_at     DATETIME(6) NULL COMMENT 'When SMS was last switched on, for consent records',
    created_at         DATETIME(6) NOT NULL,
    updated_at         DATETIME(6) NOT NULL,
    created_by         VARCHAR(64) NULL,
    updated_by         VARCHAR(64) NULL,
    version            BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_notification_preferences_public_id UNIQUE (public_id),
    CONSTRAINT uk_notification_preferences_user UNIQUE (user_id),
    CONSTRAINT fk_notification_preferences_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Reviews. One per customer and product (a deleted one is reused when they review again). Only
-- APPROVED reviews are public and counted in product_rating_stats.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE product_reviews
(
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    public_id        CHAR(36)      NOT NULL,
    product_id       BIGINT        NOT NULL,
    user_id          BIGINT        NOT NULL,
    order_id         BIGINT        NOT NULL COMMENT 'The delivered order that made the customer eligible',
    rating           INT           NOT NULL,
    title            VARCHAR(120)  NOT NULL,
    body             VARCHAR(4000) NOT NULL,
    author_name      VARCHAR(80)   NOT NULL COMMENT 'Shown publicly, e.g. Asha K.',
    status           VARCHAR(16)   NOT NULL,
    rejection_reason VARCHAR(500)  NULL COMMENT 'Shown to the author',
    moderated_by     VARCHAR(64)   NULL,
    moderated_at     DATETIME(6)   NULL,
    submitted_at     DATETIME(6)   NOT NULL COMMENT 'Last time the author wrote it',
    deleted_at       DATETIME(6)   NULL,
    created_at       DATETIME(6)   NOT NULL,
    updated_at       DATETIME(6)   NOT NULL,
    created_by       VARCHAR(64)   NULL,
    updated_by       VARCHAR(64)   NULL,
    version          BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_product_reviews_public_id UNIQUE (public_id),
    CONSTRAINT uk_product_reviews_author UNIQUE (product_id, user_id),
    CONSTRAINT fk_product_reviews_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_product_reviews_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_product_reviews_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT ck_product_reviews_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT ck_product_reviews_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_product_reviews_rejection CHECK (status <> 'REJECTED' OR rejection_reason IS NOT NULL),
    INDEX idx_product_reviews_public (product_id, status, deleted_at, submitted_at),
    INDEX idx_product_reviews_queue (status, deleted_at, id),
    INDEX idx_product_reviews_user (user_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Encrypted like issue photos; served by the API, publicly only for approved reviews.
CREATE TABLE product_review_photos
(
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    public_id    CHAR(36)     NOT NULL,
    user_id      BIGINT       NOT NULL,
    review_id    BIGINT       NULL COMMENT 'NULL until used in a review',
    file_key     VARCHAR(255) NOT NULL,
    content_type VARCHAR(32)  NOT NULL,
    size_bytes   INT          NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    created_by   VARCHAR(64)  NULL,
    updated_by   VARCHAR(64)  NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_product_review_photos_public_id UNIQUE (public_id),
    CONSTRAINT uk_product_review_photos_file UNIQUE (file_key),
    CONSTRAINT fk_product_review_photos_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_product_review_photos_review FOREIGN KEY (review_id) REFERENCES product_reviews (id),
    INDEX idx_product_review_photos_user (user_id, review_id),
    INDEX idx_product_review_photos_review (review_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Kept in step with approved reviews, under a lock on this row.
CREATE TABLE product_rating_stats
(
    product_id   BIGINT      NOT NULL,
    review_count INT         NOT NULL DEFAULT 0,
    rating_sum   INT         NOT NULL DEFAULT 0,
    count_1      INT         NOT NULL DEFAULT 0,
    count_2      INT         NOT NULL DEFAULT 0,
    count_3      INT         NOT NULL DEFAULT 0,
    count_4      INT         NOT NULL DEFAULT 0,
    count_5      INT         NOT NULL DEFAULT 0,
    updated_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (product_id),
    CONSTRAINT fk_product_rating_stats_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT ck_product_rating_stats_counts CHECK (review_count = count_1 + count_2 + count_3 + count_4 + count_5
        AND rating_sum = count_1 + 2 * count_2 + 3 * count_3 + 4 * count_4 + 5 * count_5)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Back-in-stock alerts. One row per customer and variant, reused when they subscribe again.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE stock_alert_subscriptions
(
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    public_id   CHAR(36)    NOT NULL,
    user_id     BIGINT      NOT NULL,
    variant_id  BIGINT      NOT NULL,
    status      VARCHAR(16) NOT NULL,
    notified_at DATETIME(6) NULL,
    created_at  DATETIME(6) NOT NULL,
    updated_at  DATETIME(6) NOT NULL,
    created_by  VARCHAR(64) NULL,
    updated_by  VARCHAR(64) NULL,
    version     BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_stock_alert_subscriptions_public_id UNIQUE (public_id),
    CONSTRAINT uk_stock_alert_subscriptions_user_variant UNIQUE (user_id, variant_id),
    CONSTRAINT fk_stock_alert_subscriptions_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_stock_alert_subscriptions_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT ck_stock_alert_subscriptions_status CHECK (status IN ('ACTIVE', 'NOTIFIED', 'CANCELLED')),
    INDEX idx_stock_alert_subscriptions_variant (variant_id, status, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Abandoned cart reminders: the activity time a reminder was sent for, so each idle cart gets one.
-- ---------------------------------------------------------------------------------------------
ALTER TABLE carts
    ADD COLUMN reminded_activity_at DATETIME(6) NULL COMMENT 'last_activity_at when the reminder was sent',
    ADD INDEX idx_carts_user_activity (user_id, last_activity_at);
