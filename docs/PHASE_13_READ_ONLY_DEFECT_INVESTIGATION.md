# Phase 13 — Read-Only Defect Investigation and Root-Cause Analysis

**Investigation Date:** 2026-12-13  
**Mode:** Strictly read-only (zero source, test, config, schema, or database modifications performed)

---

## A. Environment and Git Integrity

- **Branch:** `phase-6-simplification`
- **HEAD:** `4a9873f696d889692470da7909f296a2a9d54e833` (`4a9873f`)
- **Working Tree Status (`git status --short`):** Only the three Phase 9–11 untracked report files (`docs/PHASE_9_LOCAL_COMMIT_REPORT.md`, `docs/PHASE_10_POST_COMMIT_VALIDATION_REPORT.md`, `docs/PHASE_11_GITHUB_SYNC_AUDIT.md`) exist; zero source modifications.
- **Commits Preserved:** `363c15c`, `1591c30`, `4a9873f`.
- **Database Technology & Name:** MySQL (`holiday_roster_dev` on `127.0.0.1:3306`). *(Note: Not PostgreSQL.)*
- **Runtime Availability:** Backend running on `http://127.0.0.1:8080`, frontend on `http://localhost:4174`. Docker unavailable (`20` `MySqlPersistenceIntegrationTest` tests remain skipped).

---

## B. Executive Summary

| Defect | Reported Severity | Confirmed Status | Root Cause | Recommended Action |
|---|---|---|---|---|
| **DEF-01** | High | **CONFIRMED DEFECT** *(with PO clarification optional)* | `app.js` (lines `100–101`) and `navigation.js` (line `119`) restrict `/handover` to `TEAM_LEAD \|\| MEMBER`, contradicting `HandoverService.list` (`ORG`-scoped read support), Flyway `V26`/`V27` (`HANDOVER.READ`/`HANDOVER.CREATE` for `ADMIN`/`MANAGER`), and `roster-pages.js`/`calendar-page.js` (which check `hasPermission('HANDOVER.CREATE')` without role restriction). | Align `app.js`/`navigation.js` with `HandoverService` (or hide Handover links in `roster-pages.js`/`calendar-page.js` if PO intends `TEAM_LEAD`/`MEMBER` only). |
| **DEF-02** | Medium | **NOT A DEFECT** | Live API (`/api/v2/holidays/recurring`) and Playwright UI (`/calendar?date=2027-01-01`) both return and render `2027-01-23` (`FOURTH_SATURDAY_RECURRING`), `2027-01-24` (`SUNDAY_RECURRING`), and `2027-01-31` (`SUNDAY_RECURRING`). `2027-01-30` is the **5th Saturday**, which is a working day per `RecurringHolidayPolicy`. | No code change needed. |
| **DEF-03** | Low | **CONFIRMED DEFECT** | `holidays-pages.js` line `241` passes `canBulkImport ? bulkPanel : null` directly to native DOM `container.append(...)`. Unlike `el()`, native `Element.prototype.append(null)` coerces `null` into a literal `"null"` text node for non-`ADMIN` roles (`MANAGER`, `TEAM_LEAD`, `MEMBER`). | Replace `canBulkImport ? bulkPanel : null` with `...(canBulkImport ? [bulkPanel] : [])` in `container.append(...)`. |
| **DEF-04** | Medium | **DESIGN DECISION — OWNER CONFIRMATION REQUIRED** *(UI improvement recommended)* | `ReplacementService.create` (lines `185–187`) intentionally enforces ownership (`requester.getEmployeeId().equals(original.getEmployeeId())`). Because `ADMIN`/`MANAGER` have zero assigned `PRIMARY` duties, `replacements-pages.js` (lines `227–235`, `292–337`) falls back to rendering the raw numeric `Published assignment ID` input even when `ownPublished.length === 0`. | Hide the numeric `Published assignment ID` input when `ownPublished.length === 0` (and keep a dropdown-only picker when duties exist), preserving all backend ownership checks. |

---

## C. Detailed Findings

### DEF-01 — Shift Handover Authorization Failure (`CONFIRMED DEFECT`)
- **Phase 12 Observation:** `TEAM_LEAD` and `MEMBER` can open `/handover`, while `ADMIN` and `MANAGER` get Access Denied despite seeing `HANDOVER.CREATE` and `HANDOVER.READ` on `/account` and Handover links on roster screens.
- **Root Cause & Line References:**
  - Flyway `V16`, `V26`, `V27` grant `HANDOVER.READ` and `HANDOVER.CREATE` to `ADMIN` and `MANAGER`.
  - `HandoverService.list` (`HandoverService.java:74-77`) explicitly checks `if (authorization.isOrganizationScoped(actor))` so `ORG`-scoped users (`ADMIN`/`MANAGER`) can read handover reports (verified `200` for `dev_admin` in Phase 10).
  - `frontend/js/features/roster/roster-pages.js:432` and `frontend/js/features/calendar/calendar-page.js:80` show Handover action links whenever `hasPermission('HANDOVER.CREATE')` is true (so `ADMIN` sees them).
  - However, `frontend/js/app.js:100-101` and `frontend/js/components/navigation.js:119-120` add `&& (hasRole('TEAM_LEAD') || hasRole('MEMBER'))`, blocking `ADMIN` and `MANAGER` on the client route guard (`Access denied`).
- **Cross-Cutting Check:** Pre-existing frontend guard mismatch (`app.js`/`navigation.js`), **not** caused by Phase 6.
- **Minimal Correction:** Either remove the `&& (hasRole('TEAM_LEAD') || hasRole('MEMBER'))` restriction on `/handover` read routes (allowing `ADMIN`/`MANAGER` read-only access per `HandoverService.list`) or consistently gate `roster-pages.js:432` and `calendar-page.js:80` if PO confirms Handover is `TEAM_LEAD`/`MEMBER`-only.

### DEF-02 — January 2027 Recurring Holiday Calendar Gap (`NOT A DEFECT`)
- **Phase 12 Observation:** Reported missing recurring events on Jan 23, Jan 24, Jan 30, Jan 31, 2027.
- **Independent Calculation & Observed Runtime Evidence (`/api/v2/holidays/recurring` + Playwright `/calendar?date=2027-01-01`):**

| Date | Day | Expected Policy | Actual API Result | Actual UI Result |
|---|---|---|---|---|
| `2027-01-02` | Sat (1st) | Working day | Excluded (`WORKING_DAY`) | `0 events` |
| `2027-01-03` | Sun | Holiday (`SUNDAY_RECURRING`) | `SUNDAY_RECURRING` | `1 events · Sunday Recurring` |
| `2027-01-09` | Sat (2nd) | Holiday (`SECOND_SATURDAY_RECURRING`) | `SECOND_SATURDAY_RECURRING` | `1 events · Second Saturday Recurring` |
| `2027-01-10` | Sun | Holiday (`SUNDAY_RECURRING`) | `SUNDAY_RECURRING` | `1 events · Sunday Recurring` |
| `2027-01-16` | Sat (3rd) | Working day | Excluded (`WORKING_DAY`) | `0 events` |
| `2027-01-17` | Sun | Holiday (`SUNDAY_RECURRING`) | `SUNDAY_RECURRING` | `1 events · Sunday Recurring` |
| `2027-01-23` | Sat (4th) | Holiday (`FOURTH_SATURDAY_RECURRING`) | `FOURTH_SATURDAY_RECURRING` | `1 events · Fourth Saturday Recurring` |
| `2027-01-24` | Sun | Holiday (`SUNDAY_RECURRING`) | `SUNDAY_RECURRING` | `1 events · Sunday Recurring` |
| `2027-01-30` | Sat (5th) | Working day | Excluded (`WORKING_DAY`) | `0 events` |
| `2027-01-31` | Sun | Holiday (`SUNDAY_RECURRING`) | `SUNDAY_RECURRING` | `1 events · Sunday Recurring` |

- **Feb & Mar 2027 Check:** API returned all expected Sundays + 2nd/4th Saturdays (`2027-02-07`, `13`, `14`, `21`, `27`, `28`; `2027-03-07`, `13`, `14`, `21`, `27`, `28`). No month-boundary defect exists in `RecurringHolidayPolicy.java` or `calendar-page.js`.

### DEF-03 — Literal `"null"` on Holidays Page (`CONFIRMED DEFECT`)
- **Reproduction (Playwright `/holidays`):**
  - `dev_admin`: `hasNull: false`
  - `dev_manager`, `dev_tl`, `dev_member`: `hasNull: true` (literal `"null"` text node rendered in `<main>`)
- **Root Cause & Line References:**
  - `frontend/js/features/holidays/holidays-pages.js:24`: `const canBulkImport = hasRole('ADMIN') && canManage;`
  - `frontend/js/features/holidays/holidays-pages.js:241`: `container.append(..., canBulkImport ? bulkPanel : null, ...)`
  - Native `Element.prototype.append(null)` stringifies `null` to `"null"` for every role where `canBulkImport` is `false`.
- **Cross-Cutting Check:** Pre-existing UI defect, unrelated to Phase 6.
- **Minimal Correction:** Change line `241` to `...(canBulkImport ? [bulkPanel] : [])` (or append `bulkPanel` conditionally after `container.append(...)`).

### DEF-04 — Replacement Request Requires Internal Assignment ID (`DESIGN DECISION — OWNER CONFIRMATION REQUIRED`)
- **Root Cause & Line References:**
  - Backend `ReplacementService.java:185-187` enforces strict ownership: `"Employees may request replacement only for their own assignment."`
  - `ADMIN`/`MANAGER` are excluded from rotation and have `0` own `PRIMARY` duties, yet `V27` granted `ADMIN` `REPLACEMENT.REQUEST_OWN`, allowing access to `/replacements/new` (`app.js:97`).
  - `frontend/js/features/replacements/replacements-pages.js:227-235` always renders the numeric `Published assignment ID` field (`assignmentIdField`), and lines `292-337` show an info alert when `ownPublished.length === 0` without hiding the numeric input or submit button.
- **Minimal Correction:** Hide `assignmentIdField` (and disable/hide submit when `ownPublished.length === 0`) so users select only from their own human-readable `PRIMARY` duties, and confirm with PO whether `ADMIN` should retain `REPLACEMENT.REQUEST_OWN`.

---

## D. Cross-Cutting Findings

- None of DEF-01, DEF-02, DEF-03, or DEF-04 were caused by Phase 6 simplification (`SessionController`, Help/Onboarding retirement, or `LegacyApiDeprecationFilter`). All three real/UX issues (DEF-01, DEF-03, DEF-04) are pre-existing frontend UI/guard behaviors.

---

## E. Recommended Fix Sequence (Upon Approval)

1. **DEF-03 (`holidays-pages.js:241`):** 1-line safe DOM fix removing literal `"null"` for non-`ADMIN` roles.
2. **DEF-01 (`app.js:100-101`, `navigation.js:119`, `roster-pages.js:432`, `calendar-page.js:80`):** Align Handover route/nav/action visibility once PO confirms `ADMIN`/`MANAGER` read access vs. `TEAM_LEAD`/`MEMBER`-only access.
3. **DEF-04 (`replacements-pages.js:227-337`):** Replace raw numeric `Published assignment ID` fallback with a clean empty-state / dropdown-only flow while preserving backend ownership validation.

---

## F. Explicit Safety Confirmation

- Zero source code, tests, database records, schemas, or configurations were modified.
- No migrations, assignment generation, publishing, commits, pushes, or branch switches occurred.

---

## G. Final Recommendation

**NEEDS PRODUCT OWNER DECISION** (DEF-03 is ready for immediate 1-line fix approval; DEF-01 and DEF-04 benefit from brief PO confirmation on `ADMIN`/`MANAGER` Handover read access and `ADMIN` `REPLACEMENT.REQUEST_OWN`).

---

### Test Results Executed During Phase 13
- `mvn test -Dtest=RecurringHolidayPolicyTest,FinalRefinementTests,FinalTargetedFixesTests,ReconciliationTests`: **17 run, 0 failures, 0 errors, 0 skipped**.
- `node --test frontend/tests/frontend.test.mjs`: **27/27 passed, 0 failed**.
- `MySqlPersistenceIntegrationTest` (`20` tests) remains unexecuted because Docker Desktop is unavailable.
