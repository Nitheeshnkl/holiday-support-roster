# Holiday Support Roster Master Technical Handbook — Source Navigation Index (Edition 2.1)

**Scope Note:** This is a **source navigation index** linking handbook chapters and appendices to the authoritative files inspected in `main @ 26eb24a240360392f7e139d98304669def22e671`. It is not a full dump of every file in the repository.

---

## 1. Roster Engine & Policy (Chapter 4)

| Component | Exact Source Path & Verified Lines |
|---|---|
| `RosterService` constants | `src/main/java/com/holidayroster/roster/application/RosterService.java` (`67–71`) |
| `RosterService.generate(...)` | `src/main/java/com/holidayroster/roster/application/RosterService.java` (`740–952`) |
| `RosterService.publish(...)` | `src/main/java/com/holidayroster/roster/application/RosterService.java` (`1244–1320`) |
| `RosterService.validateEligibility(...)` | `src/main/java/com/holidayroster/roster/application/RosterService.java` (`1470–1483`) |
| `RosterService.Allocator` | `src/main/java/com/holidayroster/roster/application/RosterService.java` (`1731–1990`) |
| `SchedulingOrchestrator` | `src/main/java/com/holidayroster/roster/application/SchedulingOrchestrator.java` (`13–30`) |
| `RosterController` | `src/main/java/com/holidayroster/roster/web/RosterController.java` (`25–265`) |
| `RecurringHolidayPolicy` | `src/main/java/com/holidayroster/calendar/application/RecurringHolidayPolicy.java` (`17–45`) |

---

## 2. Database, Entities & API (Chapter 8, Appendices C & D)

- **Migrations (`V1`–`V31`):** `src/main/resources/db/migration/V1__*.sql` – `V31__*.sql` (`46` application tables + `flyway_schema_history` = `47` physical tables).
- **JPA Entities (`26`):** `src/main/java/com/holidayroster/**/domain/*.java` (listed individually in Appendix D, Table D.1).
- **REST Controllers (`16`):** `AccountLifecycleController`, `DevAccountsController`, `SessionController`, `AuditController`, `ApprovalGrantController`, `AvailabilityController`, `AvailabilityGrantController`, `HolidayController`, `HandoverController`, `DutyHistoryController`, `NotificationController`, `OrganizationController` (`@Deprecated` `/api/v1`), `OrganizationSettingsController`, `OrganizationV2Controller`, `ReplacementController`, `StandbyActivationController`, `StandbyVacancyController`, `RosterController`, `CsrfTokenController` (listed in Appendix C, Table C.1).

---

## 3. Configuration, Logging & Tests (Chapters 11–12, Appendices F & G)

- **Configuration:** `pom.xml`, `src/main/resources/application.yaml`, `src/main/resources/application-local.yaml`, `.env.example` (`27` variables in Appendix F, Table F.1).
- **Loggers:** `AccountLifecycleService` (`36`), `DevRoleAccountsRunner` (`44`), `InitialAdminBootstrapRunner` (`42`), `AuthenticationDiagnosticLogger` (`10`).
- **Tests:** `26` backend test classes in `src/test/java/com/holidayroster/**` verified via `target/surefire-reports/TEST-*.xml` (`117` methods: `97` executed/passed, `20` skipped in `MySqlPersistenceIntegrationTest`), `frontend/tests/frontend.test.mjs` (`28/28`), and `frontend/tests/e2e/*.mjs`.
