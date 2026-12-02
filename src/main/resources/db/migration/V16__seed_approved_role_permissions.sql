INSERT INTO permission (permission_code, description, resource_type, action_code, created_at_utc)
VALUES
    ('ORG.USER.READ', 'Read employees within authorized scope', 'EMPLOYEE', 'READ', UTC_TIMESTAMP(6)),
    ('ORG.USER.MANAGE', 'Create and update employees', 'EMPLOYEE', 'MANAGE', UTC_TIMESTAMP(6)),
    ('ORG.TEAM.MANAGE', 'Manage teams', 'TEAM', 'MANAGE', UTC_TIMESTAMP(6)),
    ('ORG.MEMBERSHIP.MANAGE', 'Manage team memberships', 'TEAM_MEMBERSHIP', 'MANAGE', UTC_TIMESTAMP(6)),
    ('ORG.ROLE.MANAGE', 'Assign approved application roles', 'ROLE_ASSIGNMENT', 'MANAGE', UTC_TIMESTAMP(6)),
    ('CALENDAR.READ', 'Read holiday calendar', 'HOLIDAY', 'READ', UTC_TIMESTAMP(6)),
    ('CALENDAR.MANAGE', 'Manage holiday calendar', 'HOLIDAY', 'MANAGE', UTC_TIMESTAMP(6)),
    ('AVAILABILITY.READ', 'Read availability within authorized scope', 'AVAILABILITY', 'READ', UTC_TIMESTAMP(6)),
    ('AVAILABILITY.MANAGE_OWN', 'Manage own availability', 'AVAILABILITY', 'MANAGE_OWN', UTC_TIMESTAMP(6)),
    ('ROSTER.READ', 'Read roster within authorized scope', 'ROSTER', 'READ', UTC_TIMESTAMP(6)),
    ('REPLACEMENT.REQUEST_OWN', 'Request replacement for own assignment', 'REPLACEMENT', 'REQUEST_OWN', UTC_TIMESTAMP(6)),
    ('REPLACEMENT.READ', 'Read replacement requests within authorized scope', 'REPLACEMENT', 'READ', UTC_TIMESTAMP(6)),
    ('HANDOVER.CREATE', 'Submit handover information for own assignment', 'HANDOVER', 'CREATE', UTC_TIMESTAMP(6)),
    ('HELP.READ', 'Read published help content', 'HELP', 'READ', UTC_TIMESTAMP(6)),
    ('HELP.MANAGE', 'Manage help content', 'HELP', 'MANAGE', UTC_TIMESTAMP(6)),
    ('NOTIFICATION.READ', 'Read own notifications', 'NOTIFICATION', 'READ', UTC_TIMESTAMP(6)),
    ('ACCOUNT.INVITE', 'Invite employee accounts', 'ACCOUNT', 'INVITE', UTC_TIMESTAMP(6)),
    ('ACCOUNT.STATUS.MANAGE', 'Manage account status', 'ACCOUNT', 'STATUS_MANAGE', UTC_TIMESTAMP(6)),
    ('ORG.AUTHORITY.MANAGE', 'Manage scoped replacement approval grants', 'AUTHORITY', 'MANAGE', UTC_TIMESTAMP(6))
ON DUPLICATE KEY UPDATE
    description = VALUES(description),
    resource_type = VALUES(resource_type),
    action_code = VALUES(action_code);

INSERT INTO role_permission (role_id, permission_id, created_at_utc)
SELECT role_row.id, permission_row.id, UTC_TIMESTAMP(6)
FROM app_role role_row
JOIN permission permission_row ON permission_row.permission_code IN (
    'ORG.USER.READ', 'ORG.USER.MANAGE', 'ORG.TEAM.MANAGE',
    'ORG.MEMBERSHIP.MANAGE', 'ORG.ROLE.MANAGE',
    'CALENDAR.READ', 'CALENDAR.MANAGE', 'AVAILABILITY.READ',
    'AVAILABILITY.MANAGE_OWN', 'ROSTER.READ',
    'REPLACEMENT.REQUEST_OWN', 'REPLACEMENT.READ', 'HANDOVER.CREATE',
    'HELP.READ', 'HELP.MANAGE', 'NOTIFICATION.READ',
    'ACCOUNT.INVITE', 'ACCOUNT.STATUS.MANAGE'
)
WHERE role_row.role_code = 'ADMIN'
ON DUPLICATE KEY UPDATE role_id = VALUES(role_id);

INSERT INTO role_permission (role_id, permission_id, created_at_utc)
SELECT role_row.id, permission_row.id, UTC_TIMESTAMP(6)
FROM app_role role_row
JOIN permission permission_row ON permission_row.permission_code IN (
    'ORG.USER.READ', 'CALENDAR.READ', 'AVAILABILITY.READ',
    'AVAILABILITY.MANAGE_OWN', 'ROSTER.READ',
    'REPLACEMENT.REQUEST_OWN', 'REPLACEMENT.READ', 'HANDOVER.CREATE',
    'HELP.READ', 'NOTIFICATION.READ'
)
WHERE role_row.role_code = 'TEAM_LEAD'
ON DUPLICATE KEY UPDATE role_id = VALUES(role_id);

INSERT INTO role_permission (role_id, permission_id, created_at_utc)
SELECT role_row.id, permission_row.id, UTC_TIMESTAMP(6)
FROM app_role role_row
JOIN permission permission_row ON permission_row.permission_code IN (
    'CALENDAR.READ', 'AVAILABILITY.MANAGE_OWN', 'ROSTER.READ',
    'REPLACEMENT.REQUEST_OWN', 'REPLACEMENT.READ', 'HANDOVER.CREATE',
    'HELP.READ', 'NOTIFICATION.READ'
)
WHERE role_row.role_code = 'MEMBER'
ON DUPLICATE KEY UPDATE role_id = VALUES(role_id);
