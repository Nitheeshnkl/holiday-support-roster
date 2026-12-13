# Phase 14 — Approved Defect Corrections and Authorization Alignment Report

**Date:** 2026-12-13  
**Initial & Final Branch:** `phase-6-simplification`  
**Initial & Final HEAD:** `4a9873f696d889692470da7909f296a2a9d54e833` (`4a9873f`) — *no commits, pushes, merges, or rebases performed*

---

## 1. Files Modified / Added and Rationale

| File | Purpose |
|---|---|
| `src/main/java/com/holidayroster/shared/security/OrganizationAuthorization.java` | Added `hasRole(Authentication, String)` helper for consistent server-side role checks. |
| `src/main/java/com/holidayroster/handover/web/HandoverController.java` | Added `@PreAuthorize("(hasRole('TEAM_LEAD') or hasRole('MEMBER')) and !hasRole('ADMIN') and !hasRole('MANAGER')")`. |
| `src/main/java/com/holidayroster/handover/application/HandoverService.java` | Added `requireHandoverParticipantRole(actor)` on `list`, `get`, and `create` so `ADMIN`/`MANAGER` are denied even on direct service calls. |
| `src/main/java/com/holidayroster/replacement/web/ReplacementController.java` | Added `@PreAuthorize("hasRole('MANAGER') and !hasRole('ADMIN') and !hasRole('TEAM_LEAD') and !hasRole('MEMBER')")` on `candidates` and `decide`. |
| `src/main/java/com/holidayroster/replacement/application/ReplacementService.java` | Added `requireManagerApproverRole(actor)` on `candidates` and `decide` while preserving ownership and active-grant checks. |
| `frontend/js/app.js` | Reinforced `/handover` and `/handover/:handoverId` route guards with `!hasRole('ADMIN') && !hasRole('MANAGER')`. |
| `frontend/js/components/navigation.js` | Reinforced Handover sidebar exclusion for `ADMIN`/`MANAGER` and removed `hasPermission('REPLACEMENT.APPROVE')` fallback bypassing `canApproveReplacements()`. |
| `frontend/js/features/calendar/calendar-page.js` | Restricted `canHandover` action link visibility to `TEAM_LEAD` / `MEMBER` (excluding `ADMIN` and `MANAGER`). |
| `frontend/js/features/roster/roster-pages.js` | Restricted `canHandover` action link visibility to `TEAM_LEAD` / `MEMBER` (excluding `ADMIN` and `MANAGER`). |
| `frontend/js/state/session-store.js` | Restricted `canApproveReplacements()` to `MANAGER` (excluding `ADMIN`, `TEAM_LEAD`, and `MEMBER`). |
| `frontend/js/features/replacements/replacements-pages.js` | Removed raw numeric `Published assignment ID` `<input type="number">` fallback; renders human-readable `<select name="originalAssignmentId">` for eligible `PRIMARY` duties or empty-state alert with submit disabled (`disabled: true`). |
| `frontend/js/features/holidays/holidays-pages.js` | Replaced `canBulkImport ? bulkPanel : null` in `container.append(...)` with `...(canBulkImport ? [bulkPanel] : [])` to eliminate literal `"null"` text node for non-`ADMIN` roles. |
| `frontend/js/api/mock-adapter.js` | Enforced Handover (`TEAM_LEAD`/`MEMBER` only) and Replacement approval (`MANAGER` only, updating `approver@company.local` mock fixture role to `MANAGER`). |
| `src/test/java/com/holidayroster/Phase14AuthorizationAlignmentTest.java` *(new)* | Added unit/annotation tests for Handover role access, Manager-only replacement approval, and Jan 2027 `RecurringHolidayPolicy`. |
| `src/test/java/com/holidayroster/integration/MySqlPersistenceIntegrationTest.java` | Added `ROLE_MANAGER` authority to mock approver in replacement integration test. |
| `frontend/tests/frontend.test.mjs` | Updated `canApproveReplacements()` tests for `MANAGER` vs `ADMIN`/`TEAM_LEAD`/`MEMBER` and added Phase 14 regression assertions. |

---

## 2. Final Authorization Matrix

| Functionality | ADMIN | MANAGER | TEAM_LEAD | MEMBER |
|---|---|---|---|---|
| **Handover access** | **Denied** | **Denied** | **Existing permitted access** | **Existing permitted access** |
| **Submit own replacement request** | Existing permission (`REPLACEMENT.REQUEST_OWN`, 0 eligible duties) | Existing permission | Existing permission | Existing permission |
| **Approve/reject replacement** | **Denied** | **Allowed** | **Denied** | **Denied** |

---

## 3. Automated & Live Runtime Verification

- **Backend (`mvn clean test`):** **117 run, 0 failures, 0 errors, 20 skipped** (`MySqlPersistenceIntegrationTest` skipped — Docker unavailable). Includes `+3` new tests in `Phase14AuthorizationAlignmentTest`.
- **Frontend (`node --test frontend/tests/frontend.test.mjs`):** **28/28 passed, 0 failed** (`+1` new Phase 14 regression test).
- **Diff Hygiene (`git diff --check`):** Clean (`0` issues).
- **Live HTTP Verification (`http://127.0.0.1:8080`):**
  - `GET /api/v2/handover-reports`: `dev_admin` → `403`, `dev_manager` → `403`, `dev_tl` → `200`, `dev_member` → `200`.
  - `GET /api/v2/replacement-requests/1/candidates` & `POST /api/v2/replacement-requests/1/decision`: `dev_admin` → `403`, `dev_tl` → `403`, `dev_member` → `403`; `dev_manager` passes `ROLE_MANAGER` gate (`404` for non-existent ID `1`).
- **Live Playwright Browser Verification (`http://localhost:4174`):**
  - `/handover`: `dev_admin` & `dev_manager` → `Access denied`; `dev_tl` & `dev_member` → `Operational handovers`.
  - `/holidays`: `hasNull: false` across all 4 roles (`dev_admin`, `dev_manager`, `dev_tl`, `dev_member`).
  - `/replacements/new`: `numInput=0` across tested roles; `submitDisabled=true` for `dev_admin` (0 eligible duties) and `submitDisabled=false` with human-readable dropdown for `dev_member` (eligible duties present).

---

## 4. Database Safety & Scope Confirmation

- Zero Flyway migrations added or modified (`V1`–`V31` untouched).
- Zero database role grants, employee records, holidays, published rosters, or assignments were modified.
- `RecurringHolidayPolicy` and the Assignment Engine were **not** modified.
- **Unresolved / Environment Limitations:** `20` MySQL Testcontainers tests remain skipped without Docker.
