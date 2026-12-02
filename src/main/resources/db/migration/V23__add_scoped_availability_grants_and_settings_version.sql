ALTER TABLE organisation_setting
    ADD COLUMN row_version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE availability_on_behalf_grant (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    grantee_user_account_id BIGINT UNSIGNED NOT NULL,
    employee_id BIGINT UNSIGNED NOT NULL,
    valid_from DATE NOT NULL,
    valid_to DATE NOT NULL,
    granted_by_user_account_id BIGINT UNSIGNED NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    revoked_at_utc DATETIME(6) NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_availability_grant_grantee FOREIGN KEY (grantee_user_account_id)
        REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT fk_availability_grant_employee FOREIGN KEY (employee_id)
        REFERENCES employee(id) ON DELETE RESTRICT,
    CONSTRAINT fk_availability_grant_grantor FOREIGN KEY (granted_by_user_account_id)
        REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT ck_availability_grant_dates CHECK (valid_to >= valid_from),
    INDEX ix_availability_grant_subject (grantee_user_account_id, employee_id, revoked_at_utc, valid_from, valid_to)
) ENGINE=InnoDB;

INSERT INTO role_permission (role_id, permission_id, created_at_utc)
SELECT role_row.id, permission_row.id, UTC_TIMESTAMP(6)
FROM app_role role_row
JOIN permission permission_row
  ON permission_row.permission_code = 'AVAILABILITY.MANAGE_ON_BEHALF'
WHERE role_row.role_code = 'TEAM_LEAD'
ON DUPLICATE KEY UPDATE role_id = VALUES(role_id);
