-- Phase 14: "Was this review helpful?" votes and product questions and answers.

ALTER TABLE product_reviews
    ADD COLUMN helpful_count INT NOT NULL DEFAULT 0 AFTER author_name,
    ADD CONSTRAINT ck_product_reviews_helpful CHECK (helpful_count >= 0);

CREATE TABLE review_helpful_votes
(
    review_id  BIGINT      NOT NULL,
    user_id    BIGINT      NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (review_id, user_id),
    CONSTRAINT fk_review_helpful_votes_review FOREIGN KEY (review_id) REFERENCES product_reviews (id) ON DELETE CASCADE,
    CONSTRAINT fk_review_helpful_votes_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_review_helpful_votes_user (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE product_questions
(
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    public_id        CHAR(36)      NOT NULL,
    product_id       BIGINT        NOT NULL,
    user_id          BIGINT        NULL COMMENT 'NULL after the asker deleted their account',
    question         VARCHAR(500)  NOT NULL,
    author_name      VARCHAR(80)   NOT NULL COMMENT 'Shown publicly, e.g. Asha K.',
    status           VARCHAR(16)   NOT NULL,
    answer           VARCHAR(2000) NULL,
    answered_by      VARCHAR(64)   NULL,
    answered_at      DATETIME(6)   NULL,
    rejection_reason VARCHAR(500)  NULL COMMENT 'Shown to the asker',
    deleted_at       DATETIME(6)   NULL,
    created_at       DATETIME(6)   NOT NULL,
    updated_at       DATETIME(6)   NOT NULL,
    created_by       VARCHAR(64)   NULL,
    updated_by       VARCHAR(64)   NULL,
    version          BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_product_questions_public_id UNIQUE (public_id),
    CONSTRAINT fk_product_questions_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_product_questions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_product_questions_status CHECK (status IN ('PENDING', 'ANSWERED', 'REJECTED')),
    CONSTRAINT ck_product_questions_answer CHECK (status <> 'ANSWERED' OR answer IS NOT NULL),
    CONSTRAINT ck_product_questions_rejection CHECK (status <> 'REJECTED' OR rejection_reason IS NOT NULL),
    INDEX idx_product_questions_product (product_id, status, answered_at),
    INDEX idx_product_questions_status (status, created_at),
    INDEX idx_product_questions_user (user_id, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
