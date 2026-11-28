CREATE TABLE help_category (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    category_code VARCHAR(60) NOT NULL,
    category_name VARCHAR(120) NOT NULL,
    display_order SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    is_published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at_utc DATETIME(6) NOT NULL,
    updated_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_help_category PRIMARY KEY (id),
    CONSTRAINT uq_help_category_code UNIQUE (category_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE help_article (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    help_category_id BIGINT UNSIGNED NOT NULL,
    article_code VARCHAR(80) NOT NULL,
    version_number INT UNSIGNED NOT NULL DEFAULT 1,
    title VARCHAR(200) NOT NULL,
    summary VARCHAR(1000) NULL,
    body_markdown MEDIUMTEXT NOT NULL,
    content_status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    published_at_utc DATETIME(6) NULL,
    authored_by_user_account_id BIGINT UNSIGNED NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    updated_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_help_article PRIMARY KEY (id),
    CONSTRAINT uq_help_article_version UNIQUE (article_code, version_number),
    CONSTRAINT ck_help_article_status CHECK (content_status IN ('DRAFT', 'PUBLISHED', 'RETIRED')),
    CONSTRAINT fk_help_article_category FOREIGN KEY (help_category_id) REFERENCES help_category(id) ON DELETE RESTRICT,
    CONSTRAINT fk_help_article_author FOREIGN KEY (authored_by_user_account_id) REFERENCES user_account(id) ON DELETE RESTRICT,
    INDEX ix_help_article_category_status (help_category_id, content_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE help_article_role (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    help_article_id BIGINT UNSIGNED NOT NULL,
    role_id BIGINT UNSIGNED NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_help_article_role PRIMARY KEY (id),
    CONSTRAINT uq_help_article_role UNIQUE (help_article_id, role_id),
    CONSTRAINT fk_help_article_role_article FOREIGN KEY (help_article_id) REFERENCES help_article(id) ON DELETE RESTRICT,
    CONSTRAINT fk_help_article_role_role FOREIGN KEY (role_id) REFERENCES app_role(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE walkthrough (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    walkthrough_code VARCHAR(80) NOT NULL,
    role_id BIGINT UNSIGNED NOT NULL,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(500) NULL,
    version_number INT UNSIGNED NOT NULL DEFAULT 1,
    content_status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    created_at_utc DATETIME(6) NOT NULL,
    updated_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_walkthrough PRIMARY KEY (id),
    CONSTRAINT uq_walkthrough_code UNIQUE (walkthrough_code),
    CONSTRAINT ck_walkthrough_status CHECK (content_status IN ('DRAFT', 'PUBLISHED', 'RETIRED')),
    CONSTRAINT fk_walkthrough_role FOREIGN KEY (role_id) REFERENCES app_role(id) ON DELETE RESTRICT,
    INDEX ix_walkthrough_role_status (role_id, content_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE walkthrough_step (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    walkthrough_id BIGINT UNSIGNED NOT NULL,
    step_number SMALLINT UNSIGNED NOT NULL,
    step_title VARCHAR(160) NOT NULL,
    instruction_text TEXT NOT NULL,
    context_key VARCHAR(100) NULL,
    created_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_walkthrough_step PRIMARY KEY (id),
    CONSTRAINT uq_walkthrough_step UNIQUE (walkthrough_id, step_number),
    CONSTRAINT fk_walkthrough_step_walkthrough FOREIGN KEY (walkthrough_id) REFERENCES walkthrough(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE user_onboarding_progress (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_account_id BIGINT UNSIGNED NOT NULL,
    walkthrough_id BIGINT UNSIGNED NOT NULL,
    walkthrough_version_number INT UNSIGNED NOT NULL,
    current_step_number SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    progress_status VARCHAR(16) NOT NULL DEFAULT 'NOT_STARTED',
    started_at_utc DATETIME(6) NULL,
    completed_at_utc DATETIME(6) NULL,
    updated_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_user_onboarding_progress PRIMARY KEY (id),
    CONSTRAINT uq_user_walkthrough_version UNIQUE (user_account_id, walkthrough_id, walkthrough_version_number),
    CONSTRAINT ck_user_onboarding_status CHECK (progress_status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED', 'SKIPPED')),
    CONSTRAINT fk_user_onboarding_account FOREIGN KEY (user_account_id) REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT fk_user_onboarding_walkthrough FOREIGN KEY (walkthrough_id) REFERENCES walkthrough(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO app_role (role_code, role_name, description, is_system_role, created_at_utc, updated_at_utc)
VALUES
    ('ADMIN', 'Administrator', 'Organisation administrator', TRUE, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('TEAM_LEAD', 'Team Lead', 'Team lead', TRUE, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
    ('MEMBER', 'Member', 'Holiday support member', TRUE, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))
ON DUPLICATE KEY UPDATE role_name = VALUES(role_name), updated_at_utc = UTC_TIMESTAMP(6);

INSERT INTO help_category (category_code, category_name, display_order, is_published, created_at_utc, updated_at_utc)
VALUES ('getting-started', 'Getting Started', 1, TRUE, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))
ON DUPLICATE KEY UPDATE category_name = VALUES(category_name), is_published = TRUE, updated_at_utc = UTC_TIMESTAMP(6);
