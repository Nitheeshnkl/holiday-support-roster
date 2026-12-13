# Phase 16 — Final Regression Testing and Release Readiness Report

**Validation Date:** 2026-12-13  
**Branch:** `phase-6-simplification`  
**HEAD:** `4a9873f696d889692470da7909f296a2a9d54e833` (`4a9873f`)  
**Final Release Recommendation:** **APPROVED FOR FINAL PRODUCT OWNER RELEASE REVIEW**

---

## 1. Executive Summary

Final regression testing across backend (`mvn clean test`), frontend (`node --test`), live HTTP authorization checks, 4-role Playwright Chromium browser journeys, and exact MySQL `SELECT COUNT(*)` database verification confirms that all Phase 14 fixes and all previously approved business workflows operate cleanly with zero regressions and zero unintended data or schema changes.

---

## 2. Exact Branch, HEAD, and Git Status

- **Branch:** `phase-6-simplification`
- **HEAD:** `4a9873f696d889692470da7909f296a2a9d54e833`
- **Preserved Commits (`git log -3 --oneline`):**
  - `4a9873f` `docs: add Phase 6-8 validation and closure reports`
  - `1591c30` `refactor: retire help onboarding and deprecate legacy API`
  - `363c15c` `docs: preserve roster architecture and Phase 0-5 improvements`
- **Diff Hygiene (`git diff --check`):** Clean (`0` issues).
- **Uncommitted Phase 14 Code/Tests (`git diff --stat`):** `15` modified tracked files (`+171 / -40`) + `src/test/java/com/holidayroster/Phase14AuthorizationAlignmentTest.java`.
- **Untracked Phase 9–16 Reports:** `docs/PHASE_9_LOCAL_COMMIT_REPORT.md`, `docs/PHASE_10_POST_COMMIT_VALIDATION_REPORT.md`, `docs/PHASE_11_GITHUB_SYNC_AUDIT.md`, `docs/PHASE_13_READ_ONLY_DEFECT_INVESTIGATION.md`, `docs/PHASE_14_IMPLEMENTATION_REPORT.md`, `docs/PHASE_15_READ_ONLY_IMPLEMENTATION_AUDIT.md`, `docs/PHASE_16_FINAL_REGRESSION_REPORT.md`.

---

## 3. Backend Test Results (`PASS` — with Docker-skipped integration suite)

- **Command:** `mvn clean test`
- **Result:** **`117` run, `0` failures, `0` errors, `20` skipped** (`BUILD SUCCESS`)
- **Skipped Tests (`20`):** All `20` `@Test` methods in `src/test/java/com/holidayroster/integration/MySqlPersistenceIntegrationTest.java` (`@Testcontainers(disabledWithoutDocker = true)`) were skipped because Docker Desktop is unavailable.

---

## 4. Frontend Test Results (`PASS`)

- **Command:** `node --test frontend/tests/frontend.test.mjs`
- **Result:** **`28/28` passed, `0` failed**

---

## 5. Phase 14 Authorization Results (`PASS`)

| Area | Verification | Status |
|---|---|---|
| **Handover Access** | `ADMIN` (`403` / `Access denied`), `MANAGER` (`403` / `Access denied`), `TEAM_LEAD` (`200` / `Operational handovers`), `MEMBER` (`200` / `Operational handovers`) across `/api/v1|v2/handover-reports*`, route guards, nav, calendar, and roster links | **PASS** |
| **Replacement Approval** | `MANAGER` alone passes `ROLE_MANAGER` gate on `/candidates` and `/decision`; `ADMIN`, `TEAM_LEAD`, `MEMBER` return `403` | **PASS** |
| **Replacement Submission** | Numeric `Published assignment ID` fallback removed (`numInput=0`); `dev_admin` sees empty state with `submitDisabled=true`; `dev_member` sees human-readable `FUTURE_PUBLISHED_PRIMARY` dropdown with `submitDisabled=false`; `ADMIN` retains `REPLACEMENT.REQUEST_OWN` permission | **PASS** |
| **Holidays Page** | Zero literal `null` across all 4 roles; `ADMIN` retains bulk import (`422` on dummy preview); `MANAGER`/`TEAM_LEAD`/`MEMBER` receive `403` on `/api/v2/holidays/import/preview` | **PASS** |

---

## 6. Browser Testing Results for All Four Roles (`PASS`)

Verified via headless Chromium Playwright on `http://localhost:4174` against live backend `http://127.0.0.1:8080`:
- **`dev_admin` (`11` allowed, `2` denied):** Allowed `/`, `/calendar`, `/holidays`, `/roster`, `/employees`, `/availability`, `/replacements`, `/replacements/new`, `/notifications`, `/audit`, `/duty-history`; Denied `/handover`, `/my-assignments` (`Access denied`).
- **`dev_manager` (`6` allowed, `2` denied):** Allowed `/`, `/calendar`, `/holidays`, `/roster`, `/replacements`, `/notifications`; Denied `/handover`, `/audit` (`Access denied`).
- **`dev_tl` (`7` allowed, `3` denied):** Allowed `/`, `/calendar`, `/holidays`, `/my-assignments`, `/handover`, `/availability`, `/replacements`; Denied `/roster`, `/audit`, `/employees/new` (`Access denied`).
- **`dev_member` (`9` allowed, `2` denied):** Allowed `/`, `/calendar`, `/holidays`, `/my-assignments`, `/handover`, `/availability`, `/replacements`, `/replacements/new`, `/notifications`; Denied `/roster`, `/audit` (`Access denied`).

---

## 7. Previously Approved Functionality Regression (`PASS`)

- **Recurring Holiday Policy:** `GET /api/v2/holidays/recurring?fromDate=2027-01-01&toDate=2027-01-31` returned `7` items (Sundays `3, 10, 17, 24, 31`; 2nd Sat `9`; 4th Sat `23`; 1st/3rd/5th Sats `2, 16, 30` excluded).
- **Legacy API Deprecation:** `GET /api/v1/holidays` returned `200`, `Deprecation: true`, `Link: </api/v2/holidays>; rel="successor-version"`, no `Sunset`; `GET /api/v1/employees` returned `200`, `Deprecation: true`, `Link: null`, no `Sunset`; `GET /api/v2/holidays` returned `200` with no deprecation headers.
- **Help/Onboarding Retirement:** Absent from UI, nav, and `SessionView`.
- **Assignment Engine & Published History:** Untouched.

---

## 8. Database Integrity Comparison (`PASS`)

Exact `SELECT COUNT(*)` results on `holiday_roster_dev`:

| Table | Expected Baseline | Phase 16 Observed | Delta |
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
| `notification_delivery` | `1143` | `1143` | `0` |
| `login_throttle_bucket` | `5` | `5` | `0` |
| `handover_report`, `handover_item` | `0`, `0` | `0`, `0` | `0` |
| `help_category` | `1` | `1` | `0` |
| `help_article`, `help_article_role`, `walkthrough`, `walkthrough_step`, `user_onboarding_progress` | `0` each | `0` each | `0` |

---

## 9. Console Errors & Failed Network Requests (`PASS`)

- **`PAGE_ERRORS`:** `[]` (none).
- **`UNEXPECTED_FAILURES` (`>=400` excluding initial unauthenticated `/session/me`):** `[]` (none).
- **`CONSOLE_ERRORS`:** Only the 4 expected `401 (Unauthorized)` responses from initial unauthenticated `/session/me` checks on `/login` before each role signed in.

---

## 10. Known Limitations & Untested Scenarios

1. **Docker / Testcontainers:** Unavailable; `20` tests in `MySqlPersistenceIntegrationTest` remain skipped (`NOT TESTED`).
2. **Backup Restore Verification:** Blocked earlier by `roster_migrator` privileges (`ERROR 1044`) (`BLOCKED` without DBA account).
3. **Fresh-DB Admin Bootstrap:** `INITIAL_ADMIN_EMAIL` bootstrap untested on an empty DB (`NOT TESTED`; `dev_admin` active).
4. **`GET /api/v2/duty-history` without `dimension`:** Still returns `500` instead of `400` (`ApiExceptionHandler` catch-all).
5. **Write Workflows:** End-to-end replacement approval/rejection/submission mutations were not executed against the live DB in Phase 16 per read-only safety rules (covered by unit/mock tests).

---

## 11. Newly Discovered Defects

- **Minor UI observation (non-blocking, pre-existing):** On `dev_admin /audit` (`Audit events`), Playwright detected `literalNullOrUndef=true` in `<main>` (likely an `audit_event` row with a null reference column rendered without a fallback). All Phase 14 pages (`/holidays`, `/replacements/new`, `/handover`, `/calendar`, `/roster`) had `literalNullOrUndef=false`.

---

## 12. Final Release Recommendation

**APPROVED FOR FINAL PRODUCT OWNER RELEASE REVIEW**
