# Holiday Support Roster — Simplification Baseline (Phase 0)

**Date:** 2026-12-13  
**Branch / HEAD:** `main` (`6ddd8ae final-eddition`, local Stages A–G improvements preserved)  
**Database:** MySQL `9.7` (`holiday_roster_dev`, `47` tables, Flyway `V1`–`V31`)

---

## 1. Current Architecture & Module Responsibilities

Modular monolith using Java 26 + Spring Boot `4.2.0` + Spring Data JPA/Hibernate (`ddl-auto: validate`) + Flyway + MySQL + Vanilla ES6+ SPA (`frontend/js/`).

- **Backend (`src/main/java/com/holidayroster/`):**
  - `account`: Session auth (`SessionController`), activation/password resets (`AccountLifecycleController`), security filters (`AbsoluteSessionFilter`, `LoginThrottleService`, `AccountUserDetailsService`), onboarding/help (`HelpOnboardingController`), local dev account runners.
  - `organization`: Employees, teams, memberships, Team Lead appointments, bulk employee CSV import (`OrganizationService`, `OrganizationV2Controller`, legacy `OrganizationController`), org timezone (`OrganizationBusinessDatePolicy`).
  - `calendar`: Holidays & CSV bulk upload (`CalendarService`, `HolidayController`), office weekend policy (`RecurringHolidayPolicy`: Sundays, 2nd & 4th Saturdays).
  - `roster`: Roster periods, deterministic branch-and-bound engine (`RosterService`, `SchedulingOrchestrator`), decision explanations (`AssignmentExplanation`), publication & revisions (`RosterController`).
  - `availability`: Availability/unavailability declarations & approvals (`AvailabilityService`, `AvailabilityGrantService`).
  - `replacement`: Replacement requests, manager approval, immediate Standby-to-Primary promotion, Standby vacancy backfill (`ReplacementService`, `StandbyActivationService`, `StandbyVacancyService`).
  - `authorization`: Scoped approval authority grants (`ApprovalGrantService`).
  - `handover`, `history`, `notification`, `audit`, `shared`: Shift handover reports, duty history projections, transactional outbox + `@Scheduled` email worker (`NotificationDeliveryWorker`), append-only audit trail, and security/exception infrastructure.
- **Frontend (`frontend/js/`):**
  - `api/`: Fetch clients targeting `/api/v2/*` (`client.js`, per-domain modules, `mock-adapter.js`).
  - `components/`: Accessible UI primitives (`data-table.js`, `dialog.js`, `alert.js`, `navigation.js`, `shell.js`, `status-badge.js`).
  - `features/`: Role-aware pages (`dashboard`, `calendar`, `holidays`, `roster`, `organization`, `availability`, `replacements`, `standby`, `handover`, `history`, `notifications`, `audit`, `help`, `onboarding`, `auth`).
  - `state/` & `utils/`: In-memory `session-store.js` (zero `localStorage` secrets), `dom.js`, `date.js`, `format.js`, `validation.js`.

---

## 2. Database Domains & Baseline Snapshot

- **Table Count:** `47` tables (`14` Org/RBAC, `3` Calendar/Availability, `11` Roster/Engine, `10` Gaps/Replacements/Handover, `9` Notifications/Audit/Help/Flyway).
- **Key Baseline Row Counts:** `employee=28`, `team=4`, `holiday=15`, `roster_period=3`, `roster_version=13`, `assignment=208`, `audit_event=87`, `notification_outbox=208`.

---

## 3. Assignment Engine Execution Flow

1. Triggered via `SchedulingOrchestrator.reconcile(...)` or `RosterController` (`createPeriod`, `reconcileExistingHolidays`, `generate`, `publish`).
2. `syncRecurringHolidaysForPeriod` materializes missing Sunday, 2nd Saturday, and 4th Saturday rows (`1st`, `3rd`, `5th` Saturdays remain working days unless configured).
3. `RosterService.generate(...)` loads eligible `ACTIVE` employees (within employment & rotation dates, excluding `ADMIN` and `MANAGER`, excluding `UNAVAILABLE` on date), computes historical `PRIMARY` credits & recency, runs bounded branch-and-bound (`25,000` nodes / `1,500 ms`), persists `assignment` + `assignment_decision_explanation`, and `publish(...)` transitions the version to `PUBLISHED` if gap-free.

---

## 4. Technical Debt, Redundancy & Contradictions Found

1. **Legacy `/api/v1` Dual Mappings:** `OrganizationController` (`/api/v1/*`) and `/api/v1` aliases on v2 controllers remain for external compatibility while frontend uses `/api/v2/*`.
2. **Optional / Zero-Row Modules (`8` tables):** `handover_report`, `handover_item`, `help_*`, `walkthrough*`, `user_onboarding_progress` have `0` rows in `holiday_roster_dev` but are wired to active UI routes; must not be dropped without Product Owner approval.
3. **Out-of-Scope Check:** Confirmed `0` occurrences of Comp-Off, Payroll, or Attendance modules in `src/main/java/` or `frontend/js/`.
4. **SOP Gaps (`3` Partial):** SOP 5 (optional external n8n trigger), SOP 11 (retention policy for `notification_delivery` / `login_throttle_bucket`), SOP 20 (Firefox/Safari/Edge not executed locally).
5. **Documentation Contradictions Resolved:** Older drafts mentioned every Saturday/Sunday or `DEV_TEST_ACCOUNTS_ENABLED`; authoritative rules are **Sundays + 2nd & 4th Saturdays** (`RecurringHolidayPolicy`) and `APP_DEV_TEST_ACCOUNTS_ENABLED`.
