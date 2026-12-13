# Phase 6 — Implementation Impact Audit (Batch 1)

**Branch:** `phase-6-simplification` (created from `main` with all prior uncommitted work preserved)  
**Database Backup:** `/Users/nitheeshvellaiyan/.gemini/antigravity/brain/98e110c5-b915-43b9-84db-a7c02a007955/scratch/holiday_roster_dev_pre_phase6.sql` (`845K`, `47` `CREATE TABLE` statements verified)  
**Baseline Tests:** Backend `109` run, `0` failures, `0` errors, `20` skipped (`MySqlPersistenceIntegrationTest` — Docker unavailable); Frontend `26/26` passed.

---

## 1. Scope A — Shift Handover (RETAIN — Untouched)

- **Preserved Backend:** `HandoverController.java`, `HandoverService.java`, `HandoverReport.java`, `HandoverItem.java`, `HandoverReportRepository.java`, `HandoverItemRepository.java`.
- **Preserved Frontend:** `frontend/js/features/handover/handover-pages.js`, `frontend/js/api/handover.js`, `/handover` route in `app.js`, and links in `calendar-page.js` & `roster-pages.js`.
- **Preserved DB Tables:** `handover_report`, `handover_item`.

---

## 2. Scope B — In-App Help & Onboarding (RETIRE — Code Only, DB Preserved)

### Exclusively Associated Files to Remove (Batch 2)
- **Backend (`2` files):**
  - `src/main/java/com/holidayroster/account/web/HelpOnboardingController.java` (`/api/v1|v2/onboarding/progress`, `/api/v1|v2/help/articles*`)
  - `src/main/java/com/holidayroster/account/application/HelpOnboardingService.java`
- **Frontend (`4` files):**
  - `frontend/js/features/help/help-pages.js`
  - `frontend/js/features/onboarding/onboarding-panel.js`
  - `frontend/js/api/help.js`
  - `frontend/js/api/onboarding.js`

### Shared Files Requiring Targeted Updates (No Shared Infra Removed)
- `src/main/java/com/holidayroster/account/web/SessionController.java`: Remove `HelpOnboardingService` dependency and `onboarding` payload lookup (preserving login, logout, password/username change, and `/session/me`).
- `src/test/java/com/holidayroster/account/security/LoginSecurityRegressionTest.java`: Remove `HelpOnboardingService` mock parameter.
- `frontend/js/app.js`: Remove `/help*` routes, imports, and `openOnboardingModal` triggers.
- `frontend/js/components/navigation.js`: Remove `Help Centre` sidebar item.
- `frontend/js/components/shell.js`: Remove `Help Centre` and `Guided tour` header controls.
- `frontend/js/api/mock-adapter.js`: Remove `/help/*` and `/onboarding/*` mock handlers.
- `frontend/tests/frontend.test.mjs`: Remove `helpApi`/`onboardingApi` test calls and add regression assertions verifying `/help` and onboarding controls are retired.

### Database & Shared Components Preserved
- **Tables Preserved Untouched (`6` tables):** `help_category`, `help_article`, `help_article_role`, `walkthrough`, `walkthrough_step`, `user_onboarding_progress` (all `0` rows; `V14__create_help_and_onboarding.sql` untouched).
- **Shared Components Preserved:** `dialog.js` (`openModal`, `confirmDialog`), `shell.js` (app shell/navigation/account menu), `icons.js`, `SessionController`.

---

## 3. Scope C — Legacy `/api/v1/*` Deprecation (Non-Breaking)

- **Affected Controllers (`12` controllers + `OrganizationController`):**
  - `OrganizationController` (`/api/v1/employees*`, `/api/v1/authorization/roles`, `/api/v1/teams*`) + `OrganizationService.createLegacyEmployee`
  - Dual `/api/v1` + `/api/v2` mappings on `SessionController`, `AccountLifecycleController`, `HelpOnboardingController` (retired in Batch 2), `HolidayController`, `RosterController`, `AvailabilityController`, `AvailabilityGrantController`, `ReplacementController`, `StandbyActivationController`, `StandbyVacancyController`, `HandoverController`, `NotificationController`, `AuditController`, `DutyHistoryController`, `ApprovalGrantController`, `CsrfTokenController`, `DevAccountsController`.
- **Planned Non-Breaking Mechanism (Batch 3):**
  - Keep all `/api/v1/*` endpoints working with identical payloads and auth.
  - Add a lightweight `OncePerRequestFilter` (`LegacyApiDeprecationFilter`) for `/api/v1/**` emitting RFC 8594 `Deprecation: true` and `Link: </api/v2/...>; rel="successor-version"` response headers (only where a verified contract-compatible `/api/v2` endpoint exists; no `Sunset` header emitted).
  - Mark `OrganizationController` and `OrganizationService.createLegacyEmployee` with `@Deprecated`.
  - Document complete endpoint mapping and consumer migration timeline in `docs/LEGACY_API_DEPRECATION_GUIDE.md`.

---

## 4. Scope D — SOP 11 Retention Assessment (Proposal Only)

- **Tables Audited:** `notification_delivery` (`861` rows, append-only SMTP attempt history FK → `notification_outbox`) and `login_throttle_bucket` (`4` rows, IP/account rate-limit counters).
- **Planned Deliverable (Batch 4):** `docs/SOP_11_RETENTION_POLICY_PROPOSAL.md` — **zero** deletion, truncation, or scheduled purge jobs implemented.

---

## 5. Rollback & Preservation Considerations

- **Git Rollback:** Working on isolated branch `phase-6-simplification`; all changes can be reverted cleanly without affecting `main`.
- **Database Rollback:** Pre-Phase 6 backup verified (`845K`, `47` tables); zero DDL/DML changes will be executed in Phase 6.
- **Core Assignment Engine:** `SchedulingOrchestrator`, `RosterService.Allocator`, `RecurringHolidayPolicy`, `published` roster versions, and `assignment` records remain 100% untouched.

---

## 6. Batch 1 Review Gate Findings (Pre-Batch 2 Verification)

### A. Authentication Dependency Audit
- **Zero references** to `HelpOnboardingController`, `HelpOnboardingService`, `/help`, or `/onboarding` exist in `SecurityConfiguration.java`, `AccountLifecycleService.java`, `AccountPasswordService.java`, `InitialAdminBootstrapRunner.java`, or `DevRoleAccountsRunner.java`.
- **Single shared auth class affected:** `SessionController.java` injects `HelpOnboardingService` solely to populate `SessionView.onboarding` in `login()` and `me()`. Removing `HelpOnboardingService` from `SessionController` leaves `AuthenticationManager`, `LoginThrottleService`, `AbsoluteSessionFilter`, `SessionRegistry`, CSRF tokens, password/username changes, account activation, and password resets completely unchanged.
- **Test files affected:** `LoginSecurityRegressionTest.java` (remove `HelpOnboardingService` mock) and `frontend/tests/frontend.test.mjs` (remove `helpApi`/`onboardingApi`/`onboarding.walkthroughs` assertions).

### B. Legacy `/api/v1/**` Deprecation Header Verification
- Every dual-mapped controller (`SessionController`, `AccountLifecycleController`, `HolidayController`, `RosterController`, `AvailabilityController`, `AvailabilityGrantController`, `ReplacementController`, `StandbyActivationController`, `StandbyVacancyController`, `HandoverController`, `NotificationController`, `AuditController`, `DutyHistoryController`, `ApprovalGrantController`, `CsrfTokenController`, `DevAccountsController`) and `OrganizationController` has a direct `/api/v2/...` counterpart.
- **Centralized non-breaking mechanism (Batch 3):** A `OncePerRequestFilter` matching `/api/v1/**` will add:
  - `Deprecation: true`
  - `Link: </api/v2/...>; rel="successor-version"` (computed directly from the matched `/api/v1/...` URI, verified to map to an active `/api/v2/` endpoint)
  - **No enforced `Sunset` header** in runtime responses (a provisional target timeline will be documented strictly as a proposal in `LEGACY_API_DEPRECATION_GUIDE.md`).

### C. Backup Completeness & Recoverability Verification
- Inspected `/Users/nitheeshvellaiyan/.gemini/antigravity/brain/98e110c5-b915-43b9-84db-a7c02a007955/scratch/holiday_roster_dev_pre_phase6.sql` (`845K`):
  - `CREATE TABLE`: `47` (all `47` tables present)
  - `PRIMARY KEY`: `47`
  - `FOREIGN KEY`: `94`
  - `INSERT INTO`: `28` (all populated tables exported)
  - `TRIGGERS`: `0` (none defined in `holiday_roster_dev`)
  - Dump completion footer (`-- Dump completed`): `1` (complete, untruncated)
- **Isolated restore check:** `CREATE DATABASE holiday_roster_backup_verify` returned `ERROR 1044 (42000): Access denied for user 'roster_migrator'@'127.0.0.1'` because `roster_migrator` is intentionally scoped solely to `holiday_roster_dev`. Structural completeness is verified; live restore into a separate DB requires DBA/root privilege.

### D. Remaining Risks
- `SessionView` JSON response will no longer include the `onboarding` field after Batch 2; external callers should not rely on `onboarding`, and frontend `session-store` / `app.js` will be updated in the same batch.
- `OrganizationController.createLegacyEmployee` (`POST /api/v1/employees` using `displayName`) differs in request shape from `POST /api/v2/employees` (`firstName`, `lastName`) — documented explicitly in `LEGACY_API_DEPRECATION_GUIDE.md`.
