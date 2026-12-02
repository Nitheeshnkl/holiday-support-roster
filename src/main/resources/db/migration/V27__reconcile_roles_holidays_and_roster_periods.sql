INSERT INTO app_role (role_code, role_name, description, is_system_role, created_at_utc, updated_at_utc)
VALUES (
    'MANAGER',
    'Manager',
    'Organization replacement approval manager',
    TRUE,
    UTC_TIMESTAMP(6),
    UTC_TIMESTAMP(6)
)
ON DUPLICATE KEY UPDATE
    role_name = VALUES(role_name),
    description = VALUES(description),
    updated_at_utc = UTC_TIMESTAMP(6);

INSERT INTO permission (permission_code, description, resource_type, action_code, created_at_utc)
VALUES (
    'REPLACEMENT.APPROVE',
    'Approve or reject replacement requests',
    'REPLACEMENT',
    'APPROVE',
    UTC_TIMESTAMP(6)
)
ON DUPLICATE KEY UPDATE
    description = VALUES(description),
    resource_type = VALUES(resource_type),
    action_code = VALUES(action_code);

INSERT INTO role_permission (role_id, permission_id, created_at_utc)
SELECT role_row.id, permission_row.id, UTC_TIMESTAMP(6)
FROM app_role role_row
JOIN permission permission_row ON permission_row.permission_code IN (
    'ORG.USER.READ',
    'CALENDAR.READ',
    'AVAILABILITY.READ',
    'AVAILABILITY.MANAGE_OWN',
    'ROSTER.READ',
    'REPLACEMENT.READ',
    'REPLACEMENT.REQUEST_OWN',
    'REPLACEMENT.APPROVE',
    'DUTY.REPORT.READ',
    'HANDOVER.READ',
    'HANDOVER.CREATE',
    'HELP.READ',
    'NOTIFICATION.READ'
)
WHERE role_row.role_code = 'MANAGER'
ON DUPLICATE KEY UPDATE role_id = VALUES(role_id);

INSERT INTO role_permission (role_id, permission_id, created_at_utc)
SELECT role_row.id, permission_row.id, UTC_TIMESTAMP(6)
FROM app_role role_row
JOIN permission permission_row ON permission_row.permission_code = 'AVAILABILITY.READ'
WHERE role_row.role_code = 'MEMBER'
ON DUPLICATE KEY UPDATE role_id = VALUES(role_id);

DELETE role_permission_row
FROM role_permission role_permission_row
JOIN app_role role_row ON role_permission_row.role_id = role_row.id
JOIN permission permission_row ON role_permission_row.permission_id = permission_row.id
WHERE role_row.role_code = 'ADMIN'
  AND permission_row.permission_code = 'STANDBY.ACTIVATE';

ALTER TABLE holiday
    ADD COLUMN description VARCHAR(500) NULL AFTER holiday_name,
    ADD COLUMN category VARCHAR(60) NULL AFTER description;

CREATE TABLE roster_period_holiday (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    roster_period_id BIGINT UNSIGNED NOT NULL,
    holiday_id BIGINT UNSIGNED NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_roster_period_holiday PRIMARY KEY (id),
    CONSTRAINT uq_roster_period_holiday UNIQUE (roster_period_id, holiday_id),
    CONSTRAINT fk_rph_period FOREIGN KEY (roster_period_id)
        REFERENCES roster_period(id) ON DELETE RESTRICT,
    CONSTRAINT fk_rph_holiday FOREIGN KEY (holiday_id)
        REFERENCES holiday(id) ON DELETE RESTRICT,
    INDEX ix_rph_holiday (holiday_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT IGNORE INTO roster_period_holiday (roster_period_id, holiday_id, created_at_utc)
SELECT roster_period_row.id, holiday_row.id, UTC_TIMESTAMP(6)
FROM roster_period roster_period_row
JOIN holiday holiday_row
  ON holiday_row.holiday_date BETWEEN roster_period_row.start_date AND roster_period_row.end_date
WHERE holiday_row.status = 'ACTIVE';
