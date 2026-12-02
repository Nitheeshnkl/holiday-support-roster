# Implementation Audit

## Status

The repository had a mature modular-monolith implementation, but several release-critical defects remained:

- The checkout was missing `src/main/resources/db/migration`; only the migration history in Git contained the 26 authoritative Flyway migrations.
- The v2 employee API and domain model incorrectly required employment start date.
- Employee listing lacked name/code/team filtering.
- Team Member and Team Lead team assignment was not collected as a single role-specific creation workflow.
- Calendar holiday assignment names were scoped to the caller instead of exposed as read-only calendar information.
- Roster read/write guards relied mainly on permissions and did not consistently block Team Member/Team Lead roster access.
- A notification SQL query referenced `holiday.name` instead of the migrated `holiday.holiday_name`.
- Handover creation required manual Assignment ID input instead of deriving the assignment in the normal single-assignment flow.

## Root-cause fixes

- Restored the 26 Flyway migrations from the repository implementation history and added V27 for optional employment start date plus holiday description/category schema drift.
- Made employee start date nullable in the v1/v2 contracts and JPA entity.
- Added role-specific team/team-lead assignment handling during employee creation.
- Added combined employee search and team filters at the backend and frontend.
- Removed team/own-only holiday assignment-name filtering when `CALENDAR.READ` is held.
- Added explicit backend roster read restrictions for non-Admin/Manager roles and removed the roster navigation item for them.
- Updated notification SQL to use `holiday_name`.
- Made handover Assignment ID optional and server-derived when the employee has exactly one published assignment.

## Remaining external/feature work

- SMTP activation delivery still depends on deployment environment variables.
- The bulk employee-import workflow is not present in the organization module; only bulk holiday CSV import exists.
- Replacement and invitation workflows remain governed by the existing domain permissions and should receive end-to-end manual verification with real credentials.

## New reconciliation implementation

- Added `RecurringHolidayPolicy` for Sundays and second/fourth Saturdays, with year/month/leap-day-safe `LocalDate` calculations.
- Added recurring holidays to calendar/holiday API displays while preventing duplicate database records.
- Added recurring-holiday restrictions to roster, manual assignment, and replacement eligibility.
- Added organization-local date defaults and calendar-selected date propagation for Add Holiday.
- Added employee CSV preview/confirmation workflow and row-level validation.
- Added holiday CSV recurring-collision handling and a 5000-row safety limit.
- Added Mailtrap/SMTP environment switching, configurable invitation expiry, and safe email configuration validation.
