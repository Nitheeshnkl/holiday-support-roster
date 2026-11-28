CREATE TABLE handover_report (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    assignment_id BIGINT UNSIGNED NOT NULL,
    author_user_account_id BIGINT UNSIGNED NOT NULL,
    report_status VARCHAR(16) NOT NULL DEFAULT 'SUBMITTED',
    summary VARCHAR(1000) NOT NULL,
    supersedes_handover_report_id BIGINT UNSIGNED NULL,
    submitted_at_utc DATETIME(6) NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    updated_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_handover_report PRIMARY KEY (id),
    CONSTRAINT fk_handover_report_assignment FOREIGN KEY (assignment_id) REFERENCES assignment(id) ON DELETE RESTRICT,
    CONSTRAINT fk_handover_report_author FOREIGN KEY (author_user_account_id) REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT fk_handover_report_supersedes FOREIGN KEY (supersedes_handover_report_id) REFERENCES handover_report(id) ON DELETE RESTRICT,
    CONSTRAINT ck_handover_report_status CHECK (report_status IN ('DRAFT','SUBMITTED','ARCHIVED')),
    INDEX ix_handover_assignment_status (assignment_id, report_status),
    INDEX ix_handover_author_created (author_user_account_id, created_at_utc)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE handover_item (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    handover_report_id BIGINT UNSIGNED NOT NULL,
    item_order SMALLINT UNSIGNED NOT NULL,
    item_type VARCHAR(24) NOT NULL,
    item_title VARCHAR(160) NOT NULL,
    item_content TEXT NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_handover_item PRIMARY KEY (id),
    CONSTRAINT uq_handover_item_order UNIQUE (handover_report_id, item_order),
    CONSTRAINT fk_handover_item_report FOREIGN KEY (handover_report_id) REFERENCES handover_report(id) ON DELETE RESTRICT,
    CONSTRAINT ck_handover_item_type CHECK (item_type IN ('NOTE','CONTACT','REFERENCE','ACTION_REQUIRED')),
    INDEX ix_handover_item_report (handover_report_id, item_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
