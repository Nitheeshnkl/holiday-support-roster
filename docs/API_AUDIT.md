# API Audit

## Corrected contracts

- `POST/PATCH /api/v2/employees`: employment start date is optional.
- `POST /api/v2/employees`: supports role-specific `teamId` or `teamLeadTeamIds`.
- `GET /api/v1|v2/employees`: supports `active`, `search`, and `teamId` in backend pagination.
- `GET /api/v1|v2/holidays`: returns assignment names for callers with calendar read permission.
- `/api/v1|v2/roster-periods` and roster endpoints: read/write access is restricted to roster-authorized Admin/Manager roles.
- `POST /api/v1|v2/handover-reports`: `assignmentId` may be omitted and is derived by the server for a single published assignment.

## Existing verified workflows

- Holiday import preview/commit endpoints and CSV template remain implemented.
- Account invitation, password reset, activation, lifecycle, and account-status endpoints remain implemented.
- Replacement request/list/candidate/decision endpoints remain implemented.
- Roster generation, revision, publication, manual assignment, and replacement APIs remain implemented.

## Remaining external dependency

SMTP credentials and activation base URL require deployment configuration. No fake email success is exposed.

## Reconciliation additions

- `GET /api/v1|v2/holidays/recurring` calculates Sunday and second/fourth Saturday recurring holidays for a date range.
- `POST /api/v1|v2/employees/import/preview` previews employee CSV rows without database changes.
- `POST /api/v1|v2/employees/import/confirm` persists valid employee rows and PENDING role-linked accounts without sending invitations.
- `GET /api/v1|v2/employees/import-template` supplies the employee CSV template.
- Organization settings response includes `organizationLocalDate` and recurring-holiday policy flags.
