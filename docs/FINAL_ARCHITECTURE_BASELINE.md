# Holiday Support Roster — Final Architecture Baseline (Stage A)

> [!NOTE]
> **Historical Snapshot (Stage A / Pre-Phase 6):** This document records the Stage A baseline architecture, module inventory, InnoDB row-count estimates, and test counts prior to Phase 6 simplification. Component lists and measurements below reflect that historical snapshot; subsequent changes (Help/Onboarding code retirement, `/api/v1/**` deprecation headers, and Phase 14 authorization alignment) are documented in the Phase 6–19 reports.

**Generated:** 2026-12-13  
**Git Branch / HEAD:** `main` (`6ddd8ae final-eddition`, local uncommitted edit in `docs/Master prompt`)  
**Database:** MySQL 9.7 (`holiday_roster_dev`), Flyway `V1`–`V31` applied (`47` tables)

---

## 1. Technology Stack

- **Backend:** Java 26 (`maven.compiler.release=26`), Spring Boot 4.2.0 (`spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa`, `spring-boot-starter-security`, `spring-boot-starter-validation`, `spring-boot-starter-mail`, `spring-boot-starter-actuator`, `spring-boot-starter-flyway`, `flyway-mysql`, `mysql-connector-j`).
- **Frontend:** Vanilla ES6+ single-page application (`frontend/js/`, zero third-party npm runtime dependencies) served by `frontend/dev-preview.mjs` on port `4174` (proxying `/api` to `127.0.0.1:8080`).
- **Database:** MySQL (`hibernate.ddl-auto=validate`, UTC JDBC timezone, Flyway-managed schema).
- **Testing:** JUnit 5 + Mockito + Spring Security/WebMvcTest (`mvn test`), Testcontainers MySQL (`MySqlPersistenceIntegrationTest`), and Node built-in test runner (`node --test frontend/tests/frontend.test.mjs`).

---

## 2. Application Architecture & Module Inventory

Modular monolith organized by business domain under `src/main/java/com/holidayroster/`:

| Module | Controllers | Key Services | Domain Entities |
|---|---|---|---|
| `account` | `SessionController`, `AccountLifecycleController`, `HelpOnboardingController`, `DevAccountsController` | `AccountLifecycleService`, `AccountPasswordService`, `AccountAuthenticationListener`, `HelpOnboardingService`, `SessionRevoker`, `LoginThrottleService`, `AbsoluteSessionFilter`, `AccountUserDetailsService` | `UserAccount` (mapped in `organization`), bootstrap runners (`InitialAdminBootstrapRunner`, `DevRoleAccountsRunner`) |
| `organization` | `OrganizationController` (`/api/v1`), `OrganizationV2Controller` (`/api/v2`), `OrganizationSettingsController` | `OrganizationService`, `OrganizationSettingsService`, `OrganizationBusinessDatePolicy` | `Employee`, `Team`, `TeamMembership`, `TeamLeadAssignment`, `UserAccount`, `OrganizationSetting` |
| `calendar` | `HolidayController` (`/api/v1/holidays`, `/api/v2/holidays`) | `CalendarService`, `RecurringHolidayPolicy` | `Holiday` |
| `roster` | `RosterController` (`/api/v1`, `/api/v2`) | `RosterService`, `SchedulingOrchestrator` | `RosterPeriod`, `RosterVersion`, `RosterSlot`, `GenerationRun`, `Assignment`, `AssignmentExplanation` |
| `availability` | `AvailabilityController`, `AvailabilityGrantController` | `AvailabilityService`, `AvailabilityGrantService` | `AvailabilityRecord`, `AvailabilityOnBehalfGrant` |
| `replacement` | `ReplacementController`, `StandbyActivationController`, `StandbyVacancyController` | `ReplacementService`, `StandbyActivationService`, `StandbyVacancyService` | `ReplacementRequest`, `ReplacementDecision`, `AssignmentChange`, `StandbyActivation`, `StandbyVacancy` |
| `authorization` | `ApprovalGrantController` | `ApprovalGrantService` | `ApprovalAuthorityGrant` |
| `handover` | `HandoverController` | `HandoverService` | `HandoverReport`, `HandoverItem` |
| `history` | `DutyHistoryController` | `DutyHistoryService` | Read-only JDBC projection over `assignment`, `roster_version`, `standby_activation`, `assignment_change` |
| `notification` | `NotificationController` | `NotificationService`, `NotificationDeliveryWorker`, `EmailDeliveryService` | `NotificationOutbox`, `NotificationDelivery` |
| `audit` | `AuditController` | `AuditQueryService` | `AuditEvent` |
| `shared` | `CsrfTokenController` | `OrganizationAuthorization`, `CorrelationIdFilter`, `ApiExceptionHandler`, `SecurityConfiguration`, `PasswordConfiguration` | `ApiError` |

**Scheduled Tasks (`@EnableScheduling`):**
1. `NotificationDeliveryWorker.enqueueTwoDayAssignmentReminders` (`app.notification.reminder-poll-delay-ms`, default `3600000` ms)
2. `NotificationDeliveryWorker.processPending` (`app.notification.poll-delay-ms`, default `60000` ms)

---

## 3. Database Inventory (`holiday_roster_dev`, 47 Tables)

- **Core Organization & Security (`14`):** `employee` (28), `team` (4), `team_membership` (16), `team_lead_assignment` (4), `user_account` (28), `app_role` (3), `permission` (30), `role_permission` (66), `user_role_assignment` (28), `organisation_setting` (0), `approval_authority_grant` (0), `login_throttle_bucket` (4), `account_action_token` (0), `account_invitation_idempotency` (0).
- **Calendar & Availability (`3`):** `holiday` (14), `availability_record` (0), `availability_on_behalf_grant` (0).
- **Roster Lifecycle & Engine (`11`):** `roster_period` (3), `roster_period_holiday` (14), `roster_version` (12), `roster_slot` (208), `roster_holiday_requirement_snapshot` (78), `generation_run` (13), `generation_holiday_input` (78), `generation_candidate_input` (268), `assignment` (208), `assignment_decision_explanation` (171), `roster_operation_idempotency` (13).
- **Staffing Gaps, Revisions, Replacements & Handover (`8`):** `staffing_gap` (0), `roster_revision_request` (0), `replacement_request` (0), `replacement_decision` (0), `assignment_change` (0), `standby_activation` (0), `standby_vacancy` (0), `handover_report` (0), `handover_item` (0).
- **Notifications, Audit, Help & Technical (`10`):** `notification_outbox` (208), `notification_delivery` (861), `audit_event` (87), `help_category` (0), `help_article` (0), `help_article_role` (0), `walkthrough` (0), `walkthrough_step` (0), `user_onboarding_progress` (0), `flyway_schema_history` (31).

---

## 4. Assignment Engine Overview

- **Entry Points:** `SchedulingOrchestrator.reconcile(...)` (holiday create/update/bulk-import/manual assign), `RosterService.generate(...)` / `publish(...)`, and `RosterService.reconcileExistingHolidays(...)`.
- **Eligibility:** `ACTIVE` employee, employment interval covers holiday date, `rotation_eligible_from <= date <= rotation_eligible_to`, not `ADMIN` and not `MANAGER` on `date`, no `UNAVAILABLE` record on `date`, single slot per holiday.
- **Algorithm (`RosterService.Allocator`):** Deterministic branch-and-bound (`25,000` node limit, `1,500 ms` time limit) maximizing `PRIMARY` coverage, then total coverage, minimizing descending `PRIMARY` credit vector, maximizing same-team `PRIMARY` pairs, maximizing days since last `PRIMARY` duty, and breaking ties via `SHA-256(fingerprint + slot + employeeCode)`.
- **Office Weekend Policy (`RecurringHolidayPolicy`):** Includes **every Sunday**, **2nd Saturday**, and **4th Saturday** as default recurring holidays; **1st, 3rd, and 5th Saturdays** and Monday–Friday remain normal working days unless separately configured as explicit holidays.

---

## 5. Baseline Test Results (2026-12-13)

- **Backend (`mvn test`):** `Tests run: 108, Failures: 0, Errors: 0, Skipped: 20` (`BUILD SUCCESS`). `MySqlPersistenceIntegrationTest` (`20` tests) skipped because Docker Desktop is not running.
- **Frontend (`node --test frontend/tests/frontend.test.mjs`):** `26/26` passed (`0` failed, `0` skipped).

---

## 6. Known Technical Debt & Identified Risks

1. **Weekend Policy Verification (Stage B):** Confirm `RecurringHolidayPolicy` (every Sunday, 2nd & 4th Saturday; 1st, 3rd & 5th Saturday working days) is enforced consistently across period creation, sync, reconciliation, manual assignment, and calendar/holiday views without duplicate records.
2. **Legacy `/api/v1` vs `/api/v2` Dual Mappings & Unused Artifacts:** Several controllers expose both `/api/v1` and `/api/v2` or separate `OrganizationController` (`/api/v1`) and `OrganizationV2Controller` (`/api/v2`); `roster_revision_request` / `handover` / `help` / `walkthrough` tables currently have `0` rows in `holiday_roster_dev` and require careful reference verification before any cleanup recommendation.
3. **Zero-Row Tables & Foreign Keys:** `0` rows in `holiday_roster_dev` does NOT imply unused code — features like `replacement_request`, `availability_record`, `standby_activation`, `staffing_gap`, `help_article`, `walkthrough`, and `handover_report` are actively wired in backend services, frontend routes, and tests.
4. **Java 26 + Mockito Inline Agent:** Requires careful incremental/clean compilation when editing classes mocked in `SecurityConfigurationTest`.
