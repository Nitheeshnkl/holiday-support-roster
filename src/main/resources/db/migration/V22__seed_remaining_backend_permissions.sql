INSERT INTO permission (permission_code, description, resource_type, action_code, created_at_utc)
VALUES
    ('ROSTER.GENERATE', 'Generate roster drafts', 'ROSTER', 'GENERATE', UTC_TIMESTAMP(6)),
    ('ROSTER.MANUAL_ASSIGN', 'Create or change draft roster assignments', 'ROSTER', 'MANUAL_ASSIGN', UTC_TIMESTAMP(6)),
    ('ROSTER.REVISE', 'Create immutable roster revisions', 'ROSTER', 'REVISE', UTC_TIMESTAMP(6)),
    ('ROSTER.PUBLISH', 'Publish roster versions', 'ROSTER', 'PUBLISH', UTC_TIMESTAMP(6)),
    ('STANDBY.ACTIVATE', 'Activate a designated standby for a primary duty', 'STANDBY_ACTIVATION', 'ACTIVATE', UTC_TIMESTAMP(6)),
    ('DUTY.REPORT.READ', 'Read separated duty history and fairness dimensions', 'DUTY_HISTORY', 'READ', UTC_TIMESTAMP(6)),
    ('AUDIT.READ', 'Read organization audit history', 'AUDIT_EVENT', 'READ', UTC_TIMESTAMP(6)),
    ('AVAILABILITY.MANAGE_ON_BEHALF', 'Manage employee availability within an explicit scope', 'AVAILABILITY', 'MANAGE_ON_BEHALF', UTC_TIMESTAMP(6))
ON DUPLICATE KEY UPDATE
    description = VALUES(description),
    resource_type = VALUES(resource_type),
    action_code = VALUES(action_code);

INSERT INTO role_permission (role_id, permission_id, created_at_utc)
SELECT role_row.id, permission_row.id, UTC_TIMESTAMP(6)
FROM app_role role_row
JOIN permission permission_row ON permission_row.permission_code IN (
    'ROSTER.GENERATE', 'ROSTER.MANUAL_ASSIGN', 'ROSTER.REVISE', 'ROSTER.PUBLISH',
    'STANDBY.ACTIVATE', 'DUTY.REPORT.READ', 'AUDIT.READ',
    'AVAILABILITY.MANAGE_ON_BEHALF'
)
WHERE role_row.role_code = 'ADMIN'
ON DUPLICATE KEY UPDATE role_id = VALUES(role_id);

INSERT INTO role_permission (role_id, permission_id, created_at_utc)
SELECT role_row.id, permission_row.id, UTC_TIMESTAMP(6)
FROM app_role role_row
JOIN permission permission_row ON permission_row.permission_code IN (
    'STANDBY.ACTIVATE', 'DUTY.REPORT.READ'
)
WHERE role_row.role_code = 'TEAM_LEAD'
ON DUPLICATE KEY UPDATE role_id = VALUES(role_id);

INSERT INTO role_permission (role_id, permission_id, created_at_utc)
SELECT role_row.id, permission_row.id, UTC_TIMESTAMP(6)
FROM app_role role_row
JOIN permission permission_row ON permission_row.permission_code IN ('DUTY.REPORT.READ')
WHERE role_row.role_code = 'EMPLOYEE'
ON DUPLICATE KEY UPDATE role_id = VALUES(role_id);
