CREATE TABLE approval_authority_grant (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_account_id BIGINT UNSIGNED NOT NULL,
    authority_code VARCHAR(60) NOT NULL DEFAULT 'REPLACEMENT.APPROVE',
    scope_type VARCHAR(20) NOT NULL,
    team_id BIGINT UNSIGNED NULL,
    valid_from DATE NOT NULL,
    valid_to DATE NOT NULL,
    granted_by_user_account_id BIGINT UNSIGNED NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    revoked_at_utc DATETIME(6) NULL,
    revoked_by_user_account_id BIGINT UNSIGNED NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_approval_authority_grant PRIMARY KEY (id),
    CONSTRAINT fk_approval_grant_account FOREIGN KEY (user_account_id) REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT fk_approval_grant_team FOREIGN KEY (team_id) REFERENCES team(id) ON DELETE RESTRICT,
    CONSTRAINT fk_approval_grant_grantor FOREIGN KEY (granted_by_user_account_id) REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT fk_approval_grant_revoker FOREIGN KEY (revoked_by_user_account_id) REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT ck_approval_grant_authority CHECK (authority_code = 'REPLACEMENT.APPROVE'),
    CONSTRAINT ck_approval_grant_scope CHECK (
        (scope_type = 'TEAM' AND team_id IS NOT NULL) OR
        (scope_type = 'ORGANISATION' AND team_id IS NULL)
    ),
    CONSTRAINT ck_approval_grant_dates CHECK (valid_to >= valid_from),
    INDEX ix_approval_grant_account_validity (user_account_id, authority_code, valid_from, valid_to),
    INDEX ix_approval_grant_team_authority (team_id, authority_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
