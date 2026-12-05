# Holiday Support Roster — To-Be-Resolved Register (Remaining Items Only)

All `ROSTER-001` through `ROSTER-007` defects from the QA audit have been resolved and verified. Only operational/environment items remain:

| ID | Severity | Priority | Description | Reproduction / Condition | Recommended Next Action |
|---|---|---|---|---|---|
| **OPS-001** | Medium | P2 | External SMTP email delivery is unconfigured in local `.env` | Trigger any notification outbox item (`notification_outbox` records `FAILED` / `PENDING` without SMTP relay). | Configure `EMAIL_HOST`, `EMAIL_PORT`, `EMAIL_USERNAME`, `EMAIL_PASSWORD`, and `EMAIL_FROM` in `.env` (or Mailtrap for local testing). |
| **OPS-002** | Low | P3 | Out-of-period historical holidays (`48` pre-existing rows in `2026`, `2028`–`2030`) have no covering `RosterPeriod` | View `/holidays` for dates outside active `roster_period` ranges; UI clearly displays `UNSCHEDULED (outside active roster period or pending reconciliation)`. | If those dates are needed for scheduling, create covering `RosterPeriod`s in `/roster` and run **Reconcile Existing Holidays**. |
| **OPS-003** | Low | P3 | `MySqlPersistenceIntegrationTest` skips when Docker Desktop is not running | Run `mvn test` with Docker Desktop stopped → `Tests run: 20, Skipped: 20`. | Start Docker Desktop before running `mvn test -Dtest=MySqlPersistenceIntegrationTest`. |
