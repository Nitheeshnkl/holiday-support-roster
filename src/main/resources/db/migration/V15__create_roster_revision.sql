CREATE TABLE roster_revision_request (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    source_version_id BIGINT UNSIGNED NOT NULL,
    child_version_id BIGINT UNSIGNED NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    requested_by_user_account_id BIGINT UNSIGNED NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_roster_revision_request PRIMARY KEY (id),
    CONSTRAINT uq_roster_revision_idempotency UNIQUE (idempotency_key),
    CONSTRAINT uq_roster_revision_source UNIQUE (source_version_id, idempotency_key),
    CONSTRAINT fk_roster_revision_source FOREIGN KEY (source_version_id) REFERENCES roster_version(id) ON DELETE RESTRICT,
    CONSTRAINT fk_roster_revision_child FOREIGN KEY (child_version_id) REFERENCES roster_version(id) ON DELETE RESTRICT,
    CONSTRAINT fk_roster_revision_requester FOREIGN KEY (requested_by_user_account_id) REFERENCES user_account(id) ON DELETE RESTRICT,
    INDEX ix_roster_revision_source_created (source_version_id, created_at_utc)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
