# Database Cleanup Report

## Baseline

The current checkout was missing all Flyway migrations. Historical repository migrations established 26 forward migrations.

## Restored/final schema

- Restored V1 through V26 from the repository implementation history.
- Added V27: `V27__reconcile_roles_holidays_and_roster_periods.sql`, reconciling role permissions, adding holiday `description` and `category`, and creating/backfilling roster-period holiday associations.
- Added V28: `V28__make_employment_start_optional.sql`, making `employee.employment_start_date` nullable and using a null-safe employment-date constraint.
- No table or historical assignment data was removed.
- No confirmed-obsolete table was evidenceably safe to drop, so no destructive table cleanup was performed.

## Integrity

The forward migration set was executed in a real Testcontainers MySQL 9.7 database and the full MySQL persistence integration test class passed after migration restoration.

Existing constraints preserve employee, team, role, roster, replacement, handover, and notification relationships. V27 adds a forward-only null-safe employment date constraint.

No additional employee-import table was introduced. The existing `employee`, team membership, Team Lead assignment, `user_account`, and role assignment structures are reused. No historical data was deleted.
