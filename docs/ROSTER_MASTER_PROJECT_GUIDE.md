# Holiday Support Roster Management System — Master Project & Architecture Guide

**Repository:** `Final_Roster`  
**Stack:** Java 25 / Spring Boot (`4.x`), MySQL 8+ with Flyway (`V1`–`V30`), Zero-Build ES6+ Vanilla JavaScript SPA  
**Audience:** Principal Engineers, Technical Reviewers, QA Leads, and Project Stakeholders

---

## 1. Executive Project Summary & Business Context

The **Holiday Support Roster Management System** automates and governs on-call support scheduling for public holidays, company holidays, and recurring weekend/Saturday support windows. It replaces ad-hoc spreadsheets with a transactional, auditable **Refined Modular Monolith** that enforces:

- **Fairness & Determinism:** Automated round-robin / load-balanced Primary and Standby assignments across eligible non-Admin employees.
- **Explicit Staffing Governance:** Every holiday explicitly defines `primaryCount >= 1` and `standbyCount >= 0`.
- **Atomic Roster Publication:** Holidays, manual assignments, CSV bulk imports, and approved replacements automatically produce validated, atomically published `RosterVersion` snapshots with full lineage (`AssignmentChange`, `RosterHolidayRequirementSnapshot`).
- **Role-Based Security & Scoped Authority:** Strict separation between `ADMIN`, `MANAGER`, `TEAM_LEAD`, and `MEMBER`, including scoped `ApprovalAuthorityGrant` checks and FDR-03 recusal rules.
- **Immediate Standby Promotion (ADR-014):** When a Manager approves a Primary replacement request, the designated eligible Standby employee is immediately promoted to `PRIMARY` on a newly published `RosterVersion`, with an open `StandbyVacancy` / `staffing_gap` recorded for optional backfill.

---

## 2. Complete System Architecture

### 2.1 High-Level Modular Monolith & SPA Topology

```mermaid
flowchart LR
    Browser["Browser (ES6+ Vanilla JS SPA)"] -->|HTTP + JSESSIONID + X-XSRF-TOKEN| Preview["Dev Proxy (:4174) / Static Host"]
    Preview -->|/api/v1/*| Security["Spring Security Filter Chain\n(CSRF, Session, AbsoluteSessionFilter)"]
    Security --> Controllers["Domain Web Controllers\n(account, organization, calendar, roster, availability, replacement, notification, audit)"]
    Controllers --> Orchestrator["SchedulingOrchestrator"]
    Controllers --> Services["Domain Application Services"]
    Orchestrator --> RosterSvc["RosterService (Assignment Engine & Atomic Publish)"]
    Services --> Repositories["Spring Data JPA & JdbcTemplate"]
    Repositories --> MySQL[("MySQL 8+ (holiday_roster_dev)\nFlyway V1–V30")]
    Services --> Outbox["notification_outbox + in-app notifications"]
```

### 2.2 Holiday Creation & Scheduling Flow

```mermaid
sequenceDiagram
    actor AdminMgr as Admin / Manager
    participant UI as holidays-pages.js
    participant Cal as CalendarService
    participant Orch as SchedulingOrchestrator
    participant Roster as RosterService
    participant DB as MySQL

    AdminMgr->>UI: Create Holiday / CSV Import (SYSTEM or MANUAL)
    UI->>Cal: POST /api/v1/holidays or /import/commit
    Cal->>DB: Save Holiday(s) + AuditEvent
    Cal->>Orch: reconcile(...)
    Orch->>Roster: rerunAndPublishAfterHolidayChange(...)
    Roster->>DB: Load active rotation-eligible employees, availability, prior workload
    Roster->>DB: Create new RosterVersion (PUBLISHED), supersede prior version
    Roster->>DB: Enqueue NotificationOutbox entries
    Roster-->>UI: Return saved holiday + published roster state
```

### 2.3 Replacement Request & Immediate Standby Promotion Flow (ADR-014)

```mermaid
sequenceDiagram
    actor Member as Primary Employee
    actor Manager as Scoped Manager
    participant RepSvc as ReplacementService
    participant DB as MySQL

    Member->>RepSvc: POST /api/v1/replacements (originalAssignmentId)
    RepSvc->>DB: Snapshot suggestedStandbyAssignmentId & candidate availability
    RepSvc-->>Member: 201 Created (AWAITING_MANAGER_DECISION or UNRESOLVED_STAFFING_GAP)
    Manager->>RepSvc: POST /api/v1/replacements/{id}/decision (APPROVED)
    RepSvc->>RepSvc: Revalidate grant, recusal (FDR-03), candidate eligibility & availability
    RepSvc->>DB: Create child RosterVersion, promote Standby -> PRIMARY, publish immediately
    RepSvc->>DB: Supersede parent RosterVersion, record AssignmentChange & StandbyVacancy/staffing_gap
    RepSvc->>DB: Enqueue notifications for requester & promoted Standby
```

---

## 3. Technology Stack & Justification

| Layer | Technology | Rationale |
|---|---|---|
| **Backend Runtime** | Java 25, Spring Boot, Spring Security, Spring Data JPA, JDBC | Mature transactional ACID guarantees (`@Transactional`), declarative security, and clean modular boundaries. |
| **Database & Migrations** | MySQL 8+, Flyway (`V1`–`V30`) | Strict relational integrity, row-level locking (`findByIdForUpdate`), and deterministic schema evolution. |
| **Frontend** | Zero-build ES6+ Vanilla JavaScript SPA + CSS design tokens | Zero bundler complexity, fast startup, strict CSP compatibility, WCAG 2.2 AA contrast tokens. |
| **Dev Proxy** | Node `frontend/dev-preview.mjs` (`:4174`) | Serves static SPA assets and proxies `/api/*` to Spring Boot (`:8080`) on the same origin for cookie/CSRF parity. |
| **Testing** | JUnit 5, Mockito, Node `--test`, Playwright Chromium | Covers domain invariants, security/CSRF regressions, frontend API contract parity, and full browser E2E flows. |

---

## 4. Repository & Folder Structure Breakdown

- `src/main/java/com/holidayroster/`
  - `account/` — `SessionController`, `AccountLifecycleController`, `AccountPasswordService`, `LoginThrottleService`, `DevRoleAccountsRunner`, `InitialAdminBootstrapRunner`
  - `organization/` — `OrganizationController`, `OrganizationV2Controller`, `OrganizationSettingsController`, `OrganizationService`
  - `calendar/` — `HolidayController`, `CalendarService`, `RecurringHolidayPolicy`
  - `roster/` — `RosterController`, `SchedulingOrchestrator`, `RosterService`
  - `availability/` — `AvailabilityController`, `AvailabilityGrantController`, `AvailabilityService`, `AvailabilityGrantService`
  - `replacement/` — `ReplacementController`, `StandbyActivationController`, `StandbyVacancyController`, `ReplacementService`, `StandbyActivationService`, `StandbyVacancyService`
  - `handover/` — `HandoverController`, `HandoverService`
  - `history/` — `DutyHistoryController`, `DutyHistoryService`
  - `notification/` — `NotificationController`, `NotificationService`, `EmailDeliveryService`
  - `audit/` — `AuditController`, `AuditQueryService`
  - `authorization/` — `ApprovalGrantController`, `ApprovalGrantService`
- `src/main/resources/db/migration/` — Flyway migrations `V1` through `V30`
- `frontend/js/`
  - `core/` — HTTP `api` client, CSRF/ETag/Idempotency handling, `session-store`, router
  - `features/` — `holidays/`, `roster/`, `replacements/`, `availability/`, `organization/`, `notifications/`, `audit/`
- `frontend/tests/frontend.test.mjs` — 22 contract, security, and UI invariant tests
- `scripts/start-backend-local.sh` — Local Spring Boot startup script with env validation

---

## 5. Database Design & Flyway Migrations (`V1`–`V30`)

Key schema milestones:
- `V1`–`V7`: `audit_event`, `notification_outbox`, `employee`, `team`, `team_membership`, `team_lead_assignment`, `user_account`, `app_role`, `user_role_assignment`, unique `work_email`.
- `V8`–`V11`: `holiday`, `availability_record`, `roster_period`, `roster_version`, `roster_slot`, `assignment`, `standby_activation`, `handover_report`.
- `V12`–`V15`: `approval_authority_grant`, `replacement_request`, `replacement_decision`, `assignment_change`, help/onboarding, roster revision lineage.
- `V16`–`V27`: Role permissions (`V16`, `V22`, `V26`), invitation & replacement idempotency fingerprints (`V18`, `V20`, `V21`), login throttling (`V25`), `standby_vacancy` (`V24`), reconciled roles/holidays (`V27`).
- `V28`–`V30`: Optional `employment_start_date` (`V28`), `staffing_gap` tracking (`V29`), and availability decision statuses (`V30`).

---

## 6. Authentication, Authorization & Security Architecture

- **Session Authentication:** Stateful `JSESSIONID` HTTP-only cookie (`SameSite=Lax`).
- **CSRF Protection:** Cookie-to-header `XSRF-TOKEN` / `X-XSRF-TOKEN` enforced on mutating requests; frontend automatically bootstraps and refreshes CSRF tokens on login, logout, activation, and password reset.
- **Password Policy & Hashing:** BCrypt hashing (`>= 12` characters, `<= 72` UTF-8 bytes without brittle composition rules).
- **Brute-Force Protection:** `LoginThrottleService` backed by `login_throttle_bucket` (`LOGIN_THROTTLE_HMAC_SECRET`).
- **RBAC & Scoped Authority:**
  - Role permissions (`HOLIDAY.MANAGE`, `ROSTER.VIEW`, `REPLACEMENT.APPROVE`, `AVAILABILITY.DECIDE`, etc.) seeded in `app_permission` / `role_permission`.
  - Replacement approval requires an active `ApprovalAuthorityGrant` (`ORGANISATION` or `TEAM` scope).
  - **FDR-03 Recusal:** Requesters, affected assignees, and replacement candidates cannot approve their own replacement request.

---

## 7. Core Business Rules & Domain Policies

1. **Weekend & Saturday Holiday Eligibility:** Every **Sunday**, **2nd Saturday**, and **4th Saturday** is a valid holiday classification (`RecurringHolidayPolicy.classification(date)`) and is **fully eligible** for holiday creation, CSV bulk import, automatic scheduling, manual assignment, and replacement requests.
2. **Admin Exclusion:** Users holding an active `ADMIN` role on the holiday date are excluded from Primary and Standby duty assignments.
3. **Explicit Counts:** Every holiday specifies `primaryCount >= 1` and `standbyCount >= 0`.
4. **Unavailability Respect:** Employees with an active `UNAVAILABLE` record covering the holiday date are excluded from both automatic assignment and replacement candidate eligibility.
5. **Same-Holiday Uniqueness:** An employee cannot hold two slots on the same holiday.
6. **Optimistic Concurrency & Idempotency:** Mutations use `If-Match` (ETag / `rowVersion`) and `Idempotency-Key` headers to prevent stale overwrites and duplicate submissions.

---

## 8. Automatic Assignment Engine & Scheduling Orchestrator

- `SchedulingOrchestrator.reconcile(...)` is the single entry point invoked after holiday create, update, delete, or CSV commit.
- `RosterService.rerunAndPublishAfterHolidayChange(...)` locks the active `RosterPeriod`, inspects all active future holidays, evaluates eligible & available employees, balances duty counts fairly across the period, creates a new `RosterVersion`, marks it `PUBLISHED`, and supersedes the previous version inside one ACID transaction.
- **CSV Bulk Import:** `CalendarService.commitHolidayCsv(...)` imports all validated rows first and triggers **one** batch `SchedulingOrchestrator` run rather than re-running per row.

---

## 9. Holiday Management, Manual Assignment & CSV Bulk Import

- **Create / Edit Holiday (`/holidays/new`, `/holidays/:id`):** Supports `SYSTEM` (automatic fair assignment) and `MANUAL` (explicit employee selection matching `primaryCount + standbyCount`).
- **Persistent Manual Selection UI (`holidays-pages.js`):** Maintains a persistent `selectedEmployeesMap` with a live checkbox list (`#manual-employee-list`) and a removable **Selected employees** chip bar (`#manual-selected-employees`). Filtering by team (`#assignmentTeamId`) or searching (`#manual-employee-search`) never discards already-selected employees from other teams.
- **CSV Bulk Import (`/holidays/import`):** Two-phase **Preview -> Commit** workflow validating date format, weekday/weekend eligibility, duplicate dates, and staffing counts before persisting.

---

## 10. Unavailability & Replacement Workflows

1. **Unavailability (`/availability`):** Employees declare unavailable date ranges; overlapping requests are rejected cleanly (`409`).
2. **Replacement Request (`/replacements`):** Assigned `PRIMARY` employees request replacement on a published holiday. `ReplacementService` identifies the designated `STANDBY` assignment (`suggestedStandbyAssignmentId`) and evaluates all active employees. If zero candidates pass eligibility + availability, the request is flagged `UNRESOLVED_STAFFING_GAP`.
3. **Manager Decision (`/replacements/:id`):**
   - **Approve:** Revalidates grant, recusal, and candidate eligibility/availability. If the designated Standby employee is selected (or auto-selected), `createStandbyPromotionRevision` promotes Standby -> `PRIMARY` on a newly **published** `RosterVersion`, supersedes the old version, and records `AssignmentChange("STANDBY_PROMOTION")`, `StandbyVacancy`, and `staffing_gap`.
   - **Reject:** Retains the original `PRIMARY` assignment unchanged.

---

## 11. Notifications, Outbox Pattern & Email Delivery Status

- **Transactional Outbox:** `NotificationService` writes `notification_outbox` rows inside the same database transaction as the roster or replacement change so notifications are never lost on rollback or crash.
- **In-App Notifications (`/notifications`):** Promoted Standby employees, replacement requesters, and newly assigned employees immediately see unread notifications in the UI.
- **SMTP Email Delivery Status:** `EmailDeliveryService` supports SMTP delivery (`EMAIL_PROVIDER=smtp`), but in local development without SMTP credentials configured in `.env`, outbox email delivery attempts remain `PENDING` or `FAILED` while in-app notifications work normally.

---

## 12. Frontend Architecture & UI Component System

- **Zero-Build ES6+ Modules:** No webpack/vite step; browser loads `/js/main.js` directly.
- **State & Auth (`session-store.js`):** Tracks authenticated user, roles, permissions, and FDR-03 recusal checks.
- **API Layer (`frontend/js/api/`):** Centralized `apiRequest` wrapper injecting `credentials: 'include'`, `X-XSRF-TOKEN`, `If-Match`, `Idempotency-Key`, and normalizing backend `ApiError` payloads with correlation IDs.
- **Accessible Components:** Semantic forms, `aria-live` status regions, confirmation dialogs, and WCAG 2.2 AA contrast tokens.

---

## 13. API Contract & Integration Layer

| Area | Key Endpoints |
|---|---|
| **Auth & Session** | `POST /api/v1/auth/login`, `POST /api/v1/auth/logout`, `GET /api/v1/auth/session`, `POST /api/v1/auth/activation/complete` |
| **Organization** | `GET/POST /api/v1/employees`, `GET/POST /api/v1/teams`, `POST /api/v1/teams/{id}/memberships` |
| **Holidays & CSV** | `GET/POST /api/v1/holidays`, `PUT /api/v1/holidays/{id}`, `POST /api/v1/holidays/import/preview`, `POST /api/v1/holidays/import/commit` |
| **Roster** | `GET /api/v1/roster/published`, `GET /api/v1/roster/periods`, `GET /api/v1/calendar` |
| **Availability & Replacements** | `GET/POST /api/v1/availability`, `GET/POST /api/v1/replacements`, `GET /api/v1/replacements/{id}/candidates`, `POST /api/v1/replacements/{id}/decision` |
| **Governance** | `GET/POST /api/v1/approval-grants`, `GET /api/v1/notifications`, `GET /api/v1/audit` |

---

## 14. Local Development, Build, Test & Deployment Guide

- **Run Backend Tests:** `mvn test`
- **Run Frontend Tests:** `node --test frontend/tests/frontend.test.mjs`
- **Start Backend (`:8080`):**
  ```bash
  set -a && source .env && set +a
  export DB_MIGRATION_URL="$DB_URL"
  ./scripts/start-backend-local.sh
  ```
- **Start Frontend Proxy (`:4174`):**
  ```bash
  PORT=4174 BACKEND_URL=http://127.0.0.1:8080 node frontend/dev-preview.mjs
  ```

---

## 15. Critical Bug Fixes & Stabilization Summary (P0 Stabilization)

1. **Weekend & Saturday Holiday Blocking Removed:** Removed `RecurringHolidayPolicy.isRecurringHoliday(date)` rejection gates in `CalendarService` (create, update, CSV preview), `RosterService` (`validateEligibility`), and `ReplacementService` (`create`, `candidateViews`), while preserving `RecurringHolidayPolicy.classification(date)` labels. Sundays, 2nd Saturdays, and 4th Saturdays are now fully schedulable.
2. **Immediate Standby Promotion Published Atomically:** Updated `ReplacementService.decide` and `createStandbyPromotionRevision` so approving a replacement promotes the designated Standby employee to `PRIMARY` and **immediately publishes** the new `RosterVersion` (superseding the parent), instead of leaving an unreachable `DRAFT` version.
3. **Manual Assignment Multi-Team Selection Fixed:** Upgraded `holidays-pages.js` from a raw `<select multiple>` (which wiped selections when switching teams) to a persistent `selectedEmployeesMap`, checkbox list (`#manual-employee-list`), and removable **Selected employees** chip bar (`#manual-selected-employees`).

---

## 16. Senior Architecture & Technical Review Q&A (20 Questions)

1. **Why a Modular Monolith instead of microservices?**  
   Holiday changes, roster generation, version supersession, and outbox notifications must commit in one ACID transaction. A modular monolith avoids distributed sagas while keeping strict package boundaries.
2. **How do you prevent double-booking or race conditions during concurrent replacement approvals?**  
   `RosterPeriod`, `ReplacementRequest`, and `Assignment` rows are locked with pessimistic `FOR UPDATE` queries plus optimistic `If-Match` (`rowVersion`) checks.
3. **Why is `SchedulingOrchestrator` separate from `RosterService`?**  
   `SchedulingOrchestrator` provides a single application boundary for reconciling roster state after holiday/CSV/availability changes without exposing internal draft/publish mechanics to controllers.
4. **How does the system handle Sundays, 2nd Saturdays, and 4th Saturdays?**  
   `RecurringHolidayPolicy.classification(date)` tags them as `SUNDAY_RECURRING`, `SECOND_SATURDAY_RECURRING`, or `FOURTH_SATURDAY_RECURRING` for calendar display, while `CalendarService`, `RosterService`, and `ReplacementService` treat them as valid schedulable holidays.
5. **What happens if a CSV import has 50 holidays?**  
   `CalendarService` validates all rows in preview, commits all valid rows in one transaction, and triggers **one** batch `SchedulingOrchestrator` execution instead of 50 separate roster recalculations.
6. **How is fairness enforced in automatic assignment?**  
   `RosterService` scores eligible, available non-Admin employees by prior Primary/Standby duty counts within the roster period so workload is distributed evenly.
7. **Why are Admins excluded from Primary and Standby duty?**  
   `RosterService.validateEligibility` and `ReplacementService.candidateViews` query `user_role_assignment` for active `ADMIN` roles on the holiday date to enforce separation of duties.
8. **What prevents a Manager from approving their own replacement?**  
   FDR-03 recusal checks in `ReplacementService` verify the approver is neither the requester, affected assignee, nor a candidate on the request.
9. **What happens if no eligible Standby or candidate exists when a Primary employee requests replacement?**  
   The request is created with status `UNRESOLVED_STAFFING_GAP`, and approval is blocked with a clear validation message until an eligible candidate exists.
10. **Why does Standby promotion publish immediately instead of staying DRAFT?**  
    Per ADR-014, operational continuity requires the Standby employee to take over `PRIMARY` immediately upon Manager approval; any resulting empty Standby slot is tracked via `StandbyVacancy` and `staffing_gap`.
11. **How are notifications guaranteed not to be lost if email fails?**  
    They are written to `notification_outbox` in the same DB transaction as the business mutation; in-app delivery succeeds immediately and SMTP retries independently.
12. **How does the zero-build SPA protect against XSS and CSRF?**  
    DOM nodes are constructed via `el()` (`textContent`, never `innerHTML` with user data), and all mutating requests send `X-XSRF-TOKEN` matching the `XSRF-TOKEN` cookie.
13. **How do `If-Match` and `Idempotency-Key` work together?**  
    `If-Match` prevents lost updates against stale versions (`409`), while `Idempotency-Key` + request fingerprinting prevents duplicate submissions on network retries.
14. **Why is `frontend/dev-preview.mjs` used locally?**  
    It serves static ES6 modules and proxies `/api/*` to `:8080` on the same origin (`localhost:4174`), avoiding CORS/cookie `SameSite` issues in local dev.
15. **How are Flyway migrations kept safe across environments?**  
    Every schema change is an immutable numbered SQL script (`V1`–`V30`) validated at startup; MySQL integration tests also verify schema parity.
16. **How does Team Lead scoping differ from Manager scoping?**  
    `TEAM_LEAD` holds `SCOPE:TEAM:<teamId>`, restricting visibility/actions to assigned teams, whereas `MANAGER` holds `SCOPE:ORG` / `SCOPE:REPLACEMENT:ORGANISATION`.
17. **What happens to historical roster versions when a new holiday is added?**  
    A new `RosterVersion` is created and published while the prior version is marked `SUPERSEDED`, preserving full audit lineage.
18. **How does manual assignment handle multi-team selection in the UI?**  
    `holidays-pages.js` stores selections in a `Map` keyed by employee ID, renders checkboxes + removable chips, and keeps selections intact across team filter and search changes.
19. **How is login brute-force mitigated?**  
   `LoginThrottleService` tracks failed attempts per identifier/IP using HMAC-hashed keys in `login_throttle_bucket`.
20. **What is required to enable real external email delivery in production?**  
    Configure `EMAIL_HOST`, `EMAIL_PORT`, `EMAIL_USERNAME`, `EMAIL_PASSWORD`, and `EMAIL_FROM` in environment variables; no code changes are needed.
