ALTER TABLE login_throttle_bucket
    DROP CHECK ck_login_throttle_bucket_type,
    ADD CONSTRAINT ck_login_throttle_bucket_type
        CHECK (bucket_type IN ('ACCOUNT', 'IP', 'PWDMAIL', 'PWDIP'));

INSERT INTO permission (permission_code, description, resource_type, action_code, created_at_utc)
VALUES
    ('ORG.TEAM_LEAD.MANAGE', 'Appoint and manage team lead assignments', 'TEAM_LEAD_ASSIGNMENT', 'MANAGE', UTC_TIMESTAMP(6)),
    ('ORG.AUTHORITY.MANAGE', 'Manage scoped replacement approval grants', 'AUTHORITY', 'MANAGE', UTC_TIMESTAMP(6)),
    ('HANDOVER.READ', 'Read handover reports within authorized scope', 'HANDOVER', 'READ', UTC_TIMESTAMP(6))
ON DUPLICATE KEY UPDATE
    description = VALUES(description),
    resource_type = VALUES(resource_type),
    action_code = VALUES(action_code);

INSERT INTO role_permission (role_id, permission_id, created_at_utc)
SELECT role_row.id, permission_row.id, UTC_TIMESTAMP(6)
FROM app_role role_row
JOIN permission permission_row ON permission_row.permission_code IN (
    'ORG.TEAM_LEAD.MANAGE', 'ORG.AUTHORITY.MANAGE'
)
WHERE role_row.role_code = 'ADMIN'
ON DUPLICATE KEY UPDATE role_id = VALUES(role_id);

INSERT INTO role_permission (role_id, permission_id, created_at_utc)
SELECT role_row.id, permission_row.id, UTC_TIMESTAMP(6)
FROM app_role role_row
JOIN permission permission_row ON permission_row.permission_code IN (
    'HANDOVER.READ', 'DUTY.REPORT.READ'
)
WHERE role_row.role_code IN ('ADMIN', 'TEAM_LEAD', 'MEMBER')
ON DUPLICATE KEY UPDATE role_id = VALUES(role_id);
