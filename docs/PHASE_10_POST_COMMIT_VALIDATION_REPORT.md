# Phase 10 — Post-Commit Comprehensive Validation Report

**Validation Date:** 2026-12-13  
**Branch:** `phase-6-simplification`  
**Committed HEAD:** `4a9873f696d889692470da7909f296a2a9d54e833` (`4a9873f`)  
**Conclusion:** **CONDITIONAL PASS** — *Known limitations remain (`20` Testcontainers tests skipped without Docker; SQL backup restore requires DBA privileges; `INITIAL_ADMIN_EMAIL` bootstrap untested on a fresh DB; `GET /api/v2/duty-history` without `dimension` returns `500`), but zero blocking regressions or integrity issues were identified.*

---

## 1. Commit & Branch Identity

- **Branch:** `phase-6-simplification`
- **HEAD:** `4a9873f696d889692470da7909f296a2a9d54e833`
- **Approved Local Commits Verified (`git log -3 --oneline`):**
  - `4a9873f` `docs: add Phase 6-8 validation and closure reports`
  - `1591c30` `refactor: retire help onboarding and deprecate legacy API`
  - `363c15c` `docs: preserve roster architecture and Phase 0-5 improvements`
- **Working Tree:** Only `docs/PHASE_9_LOCAL_COMMIT_REPORT.md` and `docs/PHASE_10_POST_COMMIT_VALIDATION_REPORT.md` exist as untracked report files; zero source-code or database modifications were made.

---

## 2. Backend Validation (`mvn clean test`)

- **Result:** **`114` run, `0` failures, `0` errors, `20` skipped** (`BUILD SUCCESS`)
- **Skipped Tests (`20`):** All `20` `@Test` methods in `MySqlPersistenceIntegrationTest` (`@Testcontainers(disabledWithoutDocker = true)`) were skipped because Docker Desktop is unavailable (`DOCKER_UNAVAILABLE`).
- **Key Verified Suites:** `SecurityConfigurationTest` (`13/13`), `InitialAdminBootstrapRunnerTest` (`7/7`), `LoginSecurityRegressionTest` (`4/4`), `AbsoluteSessionFilterTest` (`3/3`), `LegacyApiDeprecationFilterTest` (`4/4`), `ReconciliationTests` (`6/6`), `FinalRefinementTests` (`4/4`), `FinalTargetedFixesTests` (`4/4`), `AvailabilityApprovalTest` (`2/2`), `RecurringHolidayPolicyTest`, `StandbyVacancyTest` (`2/2`).

---

## 3. Frontend Validation (`node --test frontend/tests/frontend.test.mjs`)

- **Result:** **`27/27` passed, `0` failed**
- Confirmed Help & Onboarding UI, routes, and API clients are retired while Shift Handover and all core business modules remain intact.

---

## 4. Database Integrity Results (`holiday_roster_dev`)

Exact `SELECT COUNT(*)` results compared against Phase 7 baseline:

| Table | Phase 7 Baseline | Phase 10 Post-Commit | Delta |
|---|---:|---:|---|
| Total tables (`information_schema`) | `47` | `47` | `0` |
| `employee` | `28` | `28` | `0` |
| `team` | `4` | `4` | `0` |
| `holiday` | `15` | `15` | `0` |
| `roster_period` | `3` | `3` | `0` |
| `roster_version` | `13` | `13` | `0` |
| `assignment` | `208` | `208` | `0` |
| `audit_event` | `87` | `87` | `0` |
| `notification_outbox` | `208` | `208` | `0` |
| `notification_delivery` | `1143` | `1143` | `0` |
| `login_throttle_bucket` | `5` | `5` | `0` |
| `handover_report`, `handover_item` | `0`, `0` | `0`, `0` | `0` |
| `help_category`, `help_article`, `help_article_role`, `walkthrough`, `walkthrough_step`, `user_onboarding_progress` | `1, 0, 0, 0, 0, 0` | `1, 0, 0, 0, 0, 0` | `0` |

---

## 5. Browser E2E Regression (Playwright Chromium on `http://localhost:4174`)

All **4** development roles logged in and out cleanly against the real backend (`http://127.0.0.1:8080`):
- **`dev_admin` (`11` routes):** `/` (`Overview`), `/calendar` (`Schedule Calendar`), `/holidays` (`Holidays`), `/roster` (`Roster periods`), `/employees` (`Employees and teams`), `/teams` (`Teams`), `/availability` (`My availability`), `/replacements` (`Replacement requests`), `/notifications` (`Notifications`), `/audit` (`Audit events`), `/duty-history` (`Workload and assignment history`).
- **`dev_manager` (`5` routes):** `/`, `/calendar`, `/roster`, `/replacements`, `/notifications`.
- **`dev_tl` (`6` routes):** `/`, `/calendar`, `/my-assignments` (`My Assignments`), `/handover` (`Operational handovers`), `/availability`, `/replacements`.
- **`dev_member` (`7` routes):** `/`, `/calendar`, `/my-assignments`, `/handover` (`Operational handovers`), `/availability`, `/replacements`, `/notifications`.
- **Errors:** `PAGE_ERRORS: []`, `FAILED_REQUESTS: []`, `CONSOLE_ERRORS`: only the 4 expected `401 (Unauthorized)` responses from initial unauthenticated `/session/me` checks on `/login` before each role signed in.

---

## 6. Security & Legacy API Validation

- **CSRF Enforcement:** `POST /api/v2/session/login` without `X-CSRF-TOKEN` returned `403`.
- **RBAC Enforcement:** `dev_member` requesting `GET /api/v2/audit-events` returned `403`.
- **Retired Endpoints:** `GET /api/v1/help/articles` and `GET /api/v2/onboarding/progress` returned `404`.
- **Legacy `/api/v1/**` Deprecation Headers:**
  - `GET /api/v1/session/me`, `/api/v1/holidays`, `/api/v1/handover-reports`: `200`, `Deprecation: true`, verified `Link: </api/v2/...>; rel="successor-version"`, no `Sunset`.
  - `GET /api/v1/employees`, `/api/v1/teams`: `200`, `Deprecation: true`, `Link: null`, no `Sunset`.
  - `GET /api/v2/employees`, `/api/v2/holidays`, `/api/v2/duty-history?dimension=EFFECTIVE_PUBLISHED_PRIMARY_CREDIT`: `200`, no `Deprecation`, `Link`, or `Sunset`.

---

## 7. Known Issues & Limitations

1. **Docker / Testcontainers:** Unavailable in this environment; `20` tests in `MySqlPersistenceIntegrationTest` remain skipped.
2. **Backup Restore Verification:** Structurally verified (`845K`, `47` tables), but isolated restore into a separate DB requires DBA/root privileges (`roster_migrator` returned `ERROR 1044`).
3. **Fresh-DB Admin Bootstrap:** `INITIAL_ADMIN_EMAIL` bootstrap was not tested on an empty DB because `holiday_roster_dev` already contains active `user_account` rows (`dev_admin` is active).
4. **Missing `dimension` on `GET /api/v2/duty-history`:** Returns `500` instead of `400` because `ApiExceptionHandler` falls through to `@ExceptionHandler(Exception.class)` (recorded for a separate future fix; not modified in Phase 10).
