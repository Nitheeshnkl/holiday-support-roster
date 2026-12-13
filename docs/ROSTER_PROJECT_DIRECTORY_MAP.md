# Holiday Support Roster — Project Directory Map

Quick navigation guide for developers and IT maintainers.

| Directory / File | Responsibility |
|---|---|
| `src/main/java/com/holidayroster/RosterApplication.java` | Spring Boot entry point (`@EnableScheduling`). |
| `src/main/java/com/holidayroster/account/` | Login/logout (`SessionController`), password reset/activation (`AccountLifecycleController`), security filters (`AbsoluteSessionFilter`, `LoginThrottleService`), onboarding/help (`HelpOnboardingController`), local dev account bootstrap (`DevRoleAccountsRunner`, `InitialAdminBootstrapRunner`). |
| `src/main/java/com/holidayroster/organization/` | Employees, teams, memberships, Team Leads, bulk employee CSV import (`OrganizationService`, `OrganizationV2Controller`, `OrganizationController`), org timezone settings (`OrganizationBusinessDatePolicy`). |
| `src/main/java/com/holidayroster/calendar/` | Holiday CRUD & bulk CSV import (`CalendarService`, `HolidayController`), office weekend policy (`RecurringHolidayPolicy`). |
| `src/main/java/com/holidayroster/roster/` | Roster periods, deterministic assignment engine (`RosterService`, `SchedulingOrchestrator`), decision explanations (`AssignmentExplanation`), publication & reconciliation (`RosterController`). |
| `src/main/java/com/holidayroster/availability/` | Availability/unavailability declarations, approvals, and on-behalf grants. |
| `src/main/java/com/holidayroster/replacement/` | Replacement request submission, manager approval, immediate Standby-to-Primary promotion, and Standby vacancy resolution. |
| `src/main/java/com/holidayroster/authorization/` | Scoped approval authority grants (`ApprovalGrantService`). |
| `src/main/java/com/holidayroster/handover/` | Shift handover reports & items. |
| `src/main/java/com/holidayroster/history/` | Duty history queries (`DutyHistoryService`) for dashboards, calendars, and replacement duty pickers. |
| `src/main/java/com/holidayroster/notification/` | Transactional `NotificationOutbox`, `@Scheduled` `NotificationDeliveryWorker`, `EmailDeliveryService`, and in-app notification endpoints. |
| `src/main/java/com/holidayroster/audit/` | Append-only `AuditEvent` persistence and query API. |
| `src/main/java/com/holidayroster/shared/` | Security config (`SecurityConfiguration`), authorization helper (`OrganizationAuthorization`), exception mapping (`ApiExceptionHandler`), CSRF & correlation IDs. |
| `src/main/resources/application.yaml` & `application-local.yaml` | Externalized DB, Flyway, SMTP, session, and throttling configuration. |
| `src/main/resources/db/migration/` | Flyway SQL migrations `V1` through `V31`. |
| `src/test/java/com/holidayroster/` | Backend unit/Mockito tests, security/WebMvc tests, and Testcontainers MySQL integration tests. |
| `frontend/js/api/` | Fetch API clients (`client.js`, per-domain modules, and `mock-adapter.js`). |
| `frontend/js/components/` | Reusable accessible DOM components (`data-table.js`, `dialog.js`, `alert.js`, `navigation.js`, `shell.js`, `status-badge.js`). |
| `frontend/js/features/` | Feature pages matching backend domains (`calendar/`, `roster/`, `holidays/`, `organization/`, `replacements/`, `availability/`, `dashboard/`, `notifications/`, `audit/`, `auth/`). |
| `frontend/js/state/` & `frontend/js/utils/` | Session/permission state (`session-store.js`), safe DOM helpers (`dom.js`), date/formatting/validation helpers. |
| `frontend/tests/frontend.test.mjs` | Node test suite (`node --test`) verifying API parity, security guards, UI contracts, and regressions. |
| `scripts/` | Local startup scripts (`start-backend-local.sh`, etc.). |
| `docs/` | Architecture, developer, SOP, QA, and handover documentation. |
