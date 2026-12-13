# Phase 7 — Runtime Validation and Release Readiness Report

**Validation Date:** 2026-12-13  
**Branch:** `phase-6-simplification` (`HEAD` `6ddd8ae1f78931dc5f5a5e89570c4019fd54e833`)  
**Release-Readiness Recommendation:** **READY FOR CONTROLLED GIT RELEASE (with documented Docker/Testcontainers & DBA-restore environment limitations)**

---

## 1. Environment Readiness (`PASS`)

| Component | Observed Value |
|---|---|
| **Java** | `OpenJDK 26.0.1` (Homebrew) |
| **Maven** | `Apache Maven 3.9.15` |
| **Node.js** | `v24.5.0` |
| **Playwright** | Installed globally (`/Users/nitheeshvellaiyan/.nvm/versions/node/v24.5.0/bin/playwright`) |
| **MySQL** | Running on `127.0.0.1:3306`, database `holiday_roster_dev`, `47` tables present |
| **Docker** | Unavailable (20 Testcontainers tests skipped) |
| **Backend Config** | Profile `local`, `jdbc:mysql://localhost:3306/holiday_roster_dev`, port `8080` |
| **Frontend Config** | `frontend/dev-preview.mjs` (`BACKEND_URL=http://127.0.0.1:8080`), port `4174` |

---

## 2. Backend and Frontend Startup Results (`PASS`)

- Stale pre-Phase-6 background processes (`task-4514` / `task-4515`) were stopped cleanly before validation.
- **Backend:** Started via `./scripts/start-backend-local.sh` on port `8080` (`Started RosterApplication in 4.329 seconds`; `DevRoleAccountsRunner` logged `dev_admin`, `dev_manager`, `dev_tl`, `dev_member` ready). `GET http://127.0.0.1:8080/actuator/health` returned `HTTP 200` `{"groups":["liveness","readiness"],"status":"UP"}`.
- **Frontend:** Started via `PORT=4174 BACKEND_URL=http://127.0.0.1:8080 node frontend/dev-preview.mjs` on port `4174`. `GET http://127.0.0.1:4174/` returned `HTTP 200`.

---

## 3. Authentication Test Results (`PASS WITH LIMITATION`)

| Check | Result | Notes |
|---|---|---|
| CSRF token retrieval (`GET /api/v2/session/csrf`) | **PASS** | `200`, returns CSRF token |
| Missing CSRF on `POST /api/v2/session/login` | **PASS** | `403` enforced |
| Demo dev accounts (`dev_admin`, `dev_manager`, `dev_tl`, `dev_member`) | **PASS** | All 4 return `200`, expected roles, and `hasOnboarding: false` |
| Initial admin bootstrap account (`INITIAL_ADMIN_EMAIL`) | **PASS WITH LIMITATION** | Returned `401` because `holiday_roster_dev` already contained active `user_account` rows (`InitialAdminBootstrapRunner` skips seeding when `user_account` is non-empty); `dev_admin` is the active admin account |
| `GET /api/v2/session/me` | **PASS** | `200` authenticated, `hasOnboarding: false`; `401` after logout |
| Invalid password handling | **PASS** | `401` (`UNAUTHORIZED`) |
| Logout (`POST /api/v2/session/logout`) | **PASS** | `204`, invalidates session |
| Session expiration / throttling / password reset / activation | **PASS WITH LIMITATION** | Verified via unit/security suites (`AbsoluteSessionFilterTest` `3/3`, `LoginSecurityRegressionTest` `4/4`, `SecurityConfigurationTest` `13/13`) to avoid mutating live DB records |

---

## 4. Core Business Functionality Results (`PASS`)

Verified via authenticated HTTP requests (`dev_admin`) and real headless Chromium Playwright navigation across `http://localhost:4174` (real backend, non-mock):

- **Calendar & Holidays:** `/calendar` (`Schedule Calendar`), `/holidays` (`Holidays`), `GET /api/v2/holidays` (`200`, `15` items) loaded cleanly.
- **Roster & Assignments:** `/roster` (`Roster periods`), `GET /api/v2/roster-periods` (`200`, `3` items), `GET /api/v2/roster-periods/1/roster` (`200`, `34` assignments) loaded cleanly without altering published data.
- **Organization, Availability, Replacements:** `/employees` (`Employees and teams`), `/availability` (`My availability`), `/replacements` (`Replacement requests`), `/my-assignments` (`My Assignments`) loaded cleanly (`200`).
- **Notifications, Audit & Duty History:** `/notifications` (`200`), `/audit` (`200`, `25` items), `GET /api/v2/duty-history?dimension=EFFECTIVE_PUBLISHED_PRIMARY_CREDIT` (`200`, `24` items) passed.
  - *Observed behavior:* Calling `GET /api/v2/duty-history` without the required `dimension` query parameter returns `500` (`MissingServletRequestParameterException` caught by `ApiExceptionHandler`); with `dimension` supplied (as the UI does), it returns `200`.

---

## 5. Shift Handover Results (`PASS`)

- Playwright Chromium session logged in as `dev_member` navigated to `/handover` (`Operational handovers`, `200`).
- `GET /api/v2/handover-reports` (`200`) and `GET /api/v1/handover-reports` (`200`, `Deprecation: true`, `Link: </api/v2/handover-reports>; rel="successor-version"`) succeeded.
- `handover_report` and `handover_item` tables remain intact.

---

## 6. Help/Onboarding Retirement Verification (`PASS`)

- Playwright DOM inspection on `dev_admin` Dashboard confirmed `hasHelpNav: false` and `hasGuideBtn: 0`.
- `SessionView` JSON from `/session/login` and `/session/me` does not include `onboarding`.
- Live HTTP requests to `GET /api/v1/help/articles` and `GET /api/v2/onboarding/progress` returned `404` (retired).
- Zero `404` or `500` network requests occurred during Playwright navigation across all `dev_admin` and `dev_member` routes.
- All 6 Help/Onboarding database tables remain present and untouched.

---

## 7. Legacy API Live HTTP Verification (`PASS`)

| Endpoint | HTTP Status | `Deprecation` | `Link` (`rel="successor-version"`) | `Sunset` |
|---|---:|---|---|---|
| `GET /api/v1/session/me` | `200` | `true` | `</api/v2/session/me>; rel="successor-version"` | `null` |
| `GET /api/v1/holidays` | `200` | `true` | `</api/v2/holidays>; rel="successor-version"` | `null` |
| `GET /api/v1/handover-reports` | `200` | `true` | `</api/v2/handover-reports>; rel="successor-version"` | `null` |
| `GET /api/v1/duty-history?dimension=...` | `200` | `true` | `</api/v2/duty-history>; rel="successor-version"` | `null` |
| `GET /api/v1/employees` | `200` | `true` | `null` *(omitted — contract difference)* | `null` |
| `GET /api/v1/teams` | `200` | `true` | `null` *(omitted — contract difference)* | `null` |
| `POST /api/v1/employees` (missing `displayName`) | `422` | `true` | `null` *(preserves `displayName` contract)* | `null` |
| `GET /api/v2/employees` | `200` | `null` | `null` | `null` |
| `GET /api/v2/holidays` | `200` | `null` | `null` | `null` |

---

## 8. Automated Test Results (`PASS WITH LIMITATION`)

| Suite | Command | Result |
|---|---|---|
| Backend | `mvn clean test` | **114 run, 0 failures, 0 errors, 20 skipped** (`MySqlPersistenceIntegrationTest` skipped — Docker unavailable) |
| Frontend | `node --test frontend/tests/frontend.test.mjs` | **27/27 passed, 0 failed** |
| Diff Hygiene | `git diff --check` | **Clean (0 issues)** |

---

## 9. Database Integrity Comparison (`PASS`)

Exact `SELECT COUNT(*)` results on `holiday_roster_dev`:

| Table | Phase 6 Closure Exact Count | Phase 7 Post-Validation Exact Count | Delta & Explanation |
|---|---:|---:|---|
| Total tables | `47` | `47` | `0` |
| `employee` | `28` | `28` | `0` |
| `team` | `4` | `4` | `0` |
| `holiday` | `15` | `15` | `0` |
| `roster_period` | `3` | `3` | `0` |
| `roster_version` | `13` | `13` | `0` |
| `assignment` | `208` | `208` | `0` |
| `audit_event` | `87` | `87` | `0` |
| `notification_outbox` | `208` | `208` | `0` |
| `notification_delivery` | `1143` | `1143` | `0` during Phase 7 validation |
| `login_throttle_bucket` | `5` | `5` | `0` during Phase 7 validation |
| `handover_report` | `0` | `0` | `0` |
| `handover_item` | `0` | `0` | `0` |
| `help_category` | `1` | `1` | `0` |
| `help_article`, `help_article_role`, `walkthrough`, `walkthrough_step`, `user_onboarding_progress` | `0` each | `0` each | `0` |

---

## 10. Browser Console Errors and Backend Exceptions (`PASS WITH LIMITATION`)

- **Playwright `pageerror`:** `[]` (none).
- **Playwright failed requests (`>=400`, excluding initial unauthenticated `/session/me`):** `[]` (none).
- **Playwright `console.error`:** Only the single expected `401 (Unauthorized)` on initial unauthenticated `/login` session check.
- **Backend log:** Only the intentional probe of `GET /api/v2/duty-history` without `?dimension=` logged `MissingServletRequestParameterException` (`httpStatus=500`); all valid UI/API calls succeeded cleanly.

---

## 11. Failed Tests and Unresolved Defects

- **Failed tests:** `0` across all executed backend (`114`) and frontend (`27`) tests.
- **Non-blocking observation:** `GET /api/v2/duty-history` without `?dimension=` returns `500` instead of `400` (`ApiExceptionHandler`); not a Phase 6 regression and UI always supplies `dimension`.

---

## 12. Git Working-Tree Status (`PASS`)

- **Branch:** `phase-6-simplification` (`6ddd8ae1f78931dc5f5a5e89570c4019fd54e833`).
- **Staged/Committed/Pushed:** None.
- **Summary:** `27` modified/deleted tracked files (`+1049 / -2140`), plus new Phase 0–7 documentation, `LegacyApiDeprecationFilter.java`, and `LegacyApiDeprecationFilterTest.java`. No `.env` or secret files modified/staged, no Flyway migrations added, and no Assignment Engine changes introduced in Phase 6–7.

---

## 13. Release-Readiness Recommendation

**READY FOR CONTROLLED GIT RELEASE.** All Phase 6 retirements, non-breaking `/api/v1/**` deprecation headers, Shift Handover preservation, core business flows, and database integrity checks passed live validation. Before merging to `main` in CI/CD, run `mvn test -Dtest=MySqlPersistenceIntegrationTest` in a Docker-enabled environment.
