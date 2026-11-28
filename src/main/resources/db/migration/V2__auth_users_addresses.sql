-- Phase 2: users, roles, authentication tokens, US address book.

-- ---------------------------------------------------------------------------------------------
-- Roles (lookup, seeded). Codes match com.biharibazaar.api.security.Role.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE roles
(
    code        VARCHAR(32)  NOT NULL,
    description VARCHAR(255) NOT NULL,
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (code)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO roles (code, description)
VALUES ('CUSTOMER', 'Retail customer shopping on the storefront'),
       ('ADMIN', 'Back-office administrator'),
       ('SUPER_ADMIN', 'Owner account; manages staff and administrators'),
       ('WAREHOUSE_STAFF', 'Picks, packs and ships orders at a warehouse'),
       ('SUPPORT', 'Customer support agent with read access to customers and orders');

-- ---------------------------------------------------------------------------------------------
-- Users
-- ---------------------------------------------------------------------------------------------
CREATE TABLE users
(
    id                           BIGINT       NOT NULL AUTO_INCREMENT,
    public_id                    CHAR(36)     NOT NULL,
    email                        VARCHAR(254) NOT NULL COMMENT 'Lower-cased; replaced with a placeholder on deletion',
    phone                        VARCHAR(16)  NULL COMMENT 'E.164',
    password_hash                VARCHAR(100) NULL COMMENT 'BCrypt; NULL for Google-only or invited accounts',
    full_name                    VARCHAR(120) NOT NULL,
    status                       VARCHAR(32)  NOT NULL,
    email_verified_at            DATETIME(6)  NULL,
    last_login_at                DATETIME(6)  NULL,
    marketing_opt_in             BOOLEAN      NOT NULL DEFAULT FALSE,
    marketing_consent_updated_at DATETIME(6)  NULL,
    failed_login_attempts        INT          NOT NULL DEFAULT 0,
    locked_until                 DATETIME(6)  NULL,
    password_changed_at          DATETIME(6)  NULL,
    google_subject               VARCHAR(255) NULL,
    blocked_reason               VARCHAR(500) NULL,
    deleted_at                   DATETIME(6)  NULL,
    created_at                   DATETIME(6)  NOT NULL,
    updated_at                   DATETIME(6)  NOT NULL,
    created_by                   VARCHAR(64)  NULL,
    updated_by                   VARCHAR(64)  NULL,
    version                      BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_public_id UNIQUE (public_id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT uk_users_google_subject UNIQUE (google_subject),
    CONSTRAINT ck_users_status CHECK (status IN ('PENDING_VERIFICATION', 'ACTIVE', 'BLOCKED', 'DELETED')),
    INDEX idx_users_status_created (status, created_at),
    INDEX idx_users_created_at (created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE user_roles
(
    user_id   BIGINT      NOT NULL,
    role_code VARCHAR(32) NOT NULL,
    PRIMARY KEY (user_id, role_code),
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_roles_role FOREIGN KEY (role_code) REFERENCES roles (code),
    INDEX idx_user_roles_role (role_code)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Refresh tokens: opaque, stored as HMAC-SHA256, rotated on every use. All tokens descending from
-- one login share a family_id so that reuse of a rotated token revokes the whole family.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE refresh_tokens
(
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    public_id      CHAR(36)     NOT NULL,
    user_id        BIGINT       NOT NULL,
    family_id      CHAR(36)     NOT NULL,
    token_hash     CHAR(64)     NOT NULL,
    expires_at     DATETIME(6)  NOT NULL,
    revoked_at     DATETIME(6)  NULL,
    revoked_reason VARCHAR(32)  NULL,
    replaced_by_id BIGINT       NULL,
    ip_address     VARCHAR(45)  NULL,
    user_agent     VARCHAR(255) NULL,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    created_by     VARCHAR(64)  NULL,
    updated_by     VARCHAR(64)  NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_refresh_tokens_public_id UNIQUE (public_id),
    CONSTRAINT uk_refresh_tokens_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_refresh_tokens_replaced_by FOREIGN KEY (replaced_by_id) REFERENCES refresh_tokens (id),
    CONSTRAINT ck_refresh_tokens_reason CHECK (revoked_reason IS NULL OR revoked_reason IN
        ('ROTATED', 'LOGOUT', 'LOGOUT_ALL', 'REUSE_DETECTED', 'PASSWORD_CHANGED', 'ACCOUNT_BLOCKED',
         'ACCOUNT_DELETED', 'ROLES_CHANGED')),
    INDEX idx_refresh_tokens_user (user_id, revoked_at),
    INDEX idx_refresh_tokens_family (family_id),
    INDEX idx_refresh_tokens_expires (expires_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- One-time codes (6-digit email verification OTP). Stored as HMAC, attempt-limited.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE otp_codes
(
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    public_id     CHAR(36)    NOT NULL,
    user_id       BIGINT      NOT NULL,
    purpose       VARCHAR(32) NOT NULL,
    code_hash     CHAR(64)    NOT NULL,
    attempts      INT         NOT NULL DEFAULT 0,
    max_attempts  INT         NOT NULL,
    expires_at    DATETIME(6) NOT NULL,
    consumed_at   DATETIME(6) NULL,
    superseded_at DATETIME(6) NULL,
    created_at    DATETIME(6) NOT NULL,
    updated_at    DATETIME(6) NOT NULL,
    created_by    VARCHAR(64) NULL,
    updated_by    VARCHAR(64) NULL,
    version       BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_otp_codes_public_id UNIQUE (public_id),
    CONSTRAINT fk_otp_codes_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_otp_codes_purpose CHECK (purpose IN ('EMAIL_VERIFICATION')),
    INDEX idx_otp_codes_user_purpose (user_id, purpose, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- Password reset / staff invitation tokens: single use, stored as HMAC.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE password_reset_tokens
(
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    public_id    CHAR(36)    NOT NULL,
    user_id      BIGINT      NOT NULL,
    purpose      VARCHAR(16) NOT NULL,
    token_hash   CHAR(64)    NOT NULL,
    expires_at   DATETIME(6) NOT NULL,
    used_at      DATETIME(6) NULL,
    requested_ip VARCHAR(45) NULL,
    created_at   DATETIME(6) NOT NULL,
    updated_at   DATETIME(6) NOT NULL,
    created_by   VARCHAR(64) NULL,
    updated_by   VARCHAR(64) NULL,
    version      BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_password_reset_tokens_public_id UNIQUE (public_id),
    CONSTRAINT uk_password_reset_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_password_reset_tokens_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_password_reset_tokens_purpose CHECK (purpose IN ('RESET', 'INVITE')),
    INDEX idx_password_reset_tokens_user (user_id, used_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------------------------------
-- US states and territories (USPS codes). Only rows with shippable = TRUE are accepted for
-- delivery addresses; territories and military addresses can be enabled later.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE us_states
(
    code      CHAR(2)     NOT NULL,
    name      VARCHAR(64) NOT NULL,
    category  VARCHAR(16) NOT NULL,
    shippable BOOLEAN     NOT NULL,
    PRIMARY KEY (code),
    CONSTRAINT ck_us_states_category CHECK (category IN ('STATE', 'DISTRICT', 'TERRITORY', 'MILITARY'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO us_states (code, name, category, shippable)
VALUES ('AL', 'Alabama', 'STATE', TRUE),
       ('AK', 'Alaska', 'STATE', TRUE),
       ('AZ', 'Arizona', 'STATE', TRUE),
       ('AR', 'Arkansas', 'STATE', TRUE),
       ('CA', 'California', 'STATE', TRUE),
       ('CO', 'Colorado', 'STATE', TRUE),
       ('CT', 'Connecticut', 'STATE', TRUE),
       ('DE', 'Delaware', 'STATE', TRUE),
       ('FL', 'Florida', 'STATE', TRUE),
       ('GA', 'Georgia', 'STATE', TRUE),
       ('HI', 'Hawaii', 'STATE', TRUE),
       ('ID', 'Idaho', 'STATE', TRUE),
       ('IL', 'Illinois', 'STATE', TRUE),
       ('IN', 'Indiana', 'STATE', TRUE),
       ('IA', 'Iowa', 'STATE', TRUE),
       ('KS', 'Kansas', 'STATE', TRUE),
       ('KY', 'Kentucky', 'STATE', TRUE),
       ('LA', 'Louisiana', 'STATE', TRUE),
       ('ME', 'Maine', 'STATE', TRUE),
       ('MD', 'Maryland', 'STATE', TRUE),
       ('MA', 'Massachusetts', 'STATE', TRUE),
       ('MI', 'Michigan', 'STATE', TRUE),
       ('MN', 'Minnesota', 'STATE', TRUE),
       ('MS', 'Mississippi', 'STATE', TRUE),
       ('MO', 'Missouri', 'STATE', TRUE),
       ('MT', 'Montana', 'STATE', TRUE),
       ('NE', 'Nebraska', 'STATE', TRUE),
       ('NV', 'Nevada', 'STATE', TRUE),
       ('NH', 'New Hampshire', 'STATE', TRUE),
       ('NJ', 'New Jersey', 'STATE', TRUE),
       ('NM', 'New Mexico', 'STATE', TRUE),
       ('NY', 'New York', 'STATE', TRUE),
       ('NC', 'North Carolina', 'STATE', TRUE),
       ('ND', 'North Dakota', 'STATE', TRUE),
       ('OH', 'Ohio', 'STATE', TRUE),
       ('OK', 'Oklahoma', 'STATE', TRUE),
       ('OR', 'Oregon', 'STATE', TRUE),
       ('PA', 'Pennsylvania', 'STATE', TRUE),
       ('RI', 'Rhode Island', 'STATE', TRUE),
       ('SC', 'South Carolina', 'STATE', TRUE),
       ('SD', 'South Dakota', 'STATE', TRUE),
       ('TN', 'Tennessee', 'STATE', TRUE),
       ('TX', 'Texas', 'STATE', TRUE),
       ('UT', 'Utah', 'STATE', TRUE),
       ('VT', 'Vermont', 'STATE', TRUE),
       ('VA', 'Virginia', 'STATE', TRUE),
       ('WA', 'Washington', 'STATE', TRUE),
       ('WV', 'West Virginia', 'STATE', TRUE),
       ('WI', 'Wisconsin', 'STATE', TRUE),
       ('WY', 'Wyoming', 'STATE', TRUE),
       ('DC', 'District of Columbia', 'DISTRICT', TRUE),
       ('PR', 'Puerto Rico', 'TERRITORY', FALSE),
       ('GU', 'Guam', 'TERRITORY', FALSE),
       ('VI', 'U.S. Virgin Islands', 'TERRITORY', FALSE),
       ('AS', 'American Samoa', 'TERRITORY', FALSE),
       ('MP', 'Northern Mariana Islands', 'TERRITORY', FALSE),
       ('AA', 'Armed Forces Americas', 'MILITARY', FALSE),
       ('AE', 'Armed Forces Europe', 'MILITARY', FALSE),
       ('AP', 'Armed Forces Pacific', 'MILITARY', FALSE);

-- ---------------------------------------------------------------------------------------------
-- Customer address book (US delivery addresses only).
-- default_owner_id is a generated column that makes "one default address per user" a database
-- guarantee: it is the user id only for the live default row, and NULL otherwise.
-- ---------------------------------------------------------------------------------------------
CREATE TABLE addresses
(
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    public_id        CHAR(36)     NOT NULL,
    user_id          BIGINT       NOT NULL,
    address_type     VARCHAR(16)  NOT NULL,
    full_name        VARCHAR(120) NOT NULL,
    phone            VARCHAR(16)  NOT NULL COMMENT 'E.164, US number for courier contact',
    line1            VARCHAR(100) NOT NULL,
    line2            VARCHAR(100) NULL,
    city             VARCHAR(64)  NOT NULL,
    state_code       CHAR(2)      NOT NULL,
    zip              VARCHAR(10)  NOT NULL COMMENT '12345 or 12345-6789',
    country_code     CHAR(2)      NOT NULL DEFAULT 'US',
    is_default       BOOLEAN      NOT NULL DEFAULT FALSE,
    deleted_at       DATETIME(6)  NULL,
    default_owner_id BIGINT GENERATED ALWAYS AS (IF(is_default AND deleted_at IS NULL, user_id, NULL)) STORED,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    created_by       VARCHAR(64)  NULL,
    updated_by       VARCHAR(64)  NULL,
    version          BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_addresses_public_id UNIQUE (public_id),
    CONSTRAINT uk_addresses_default_owner UNIQUE (default_owner_id),
    CONSTRAINT fk_addresses_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_addresses_state FOREIGN KEY (state_code) REFERENCES us_states (code),
    CONSTRAINT ck_addresses_country CHECK (country_code = 'US'),
    CONSTRAINT ck_addresses_type CHECK (address_type IN ('HOME', 'WORK', 'OTHER')),
    CONSTRAINT ck_addresses_zip CHECK (REGEXP_LIKE(zip, '^[0-9]{5}(-[0-9]{4})?$')),
    INDEX idx_addresses_user (user_id, deleted_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
