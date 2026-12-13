# Phase 6 — Controlled Simplification Implementation Report

**Branch:** `phase-6-simplification`  
**Git Status:** Uncommitted on local branch `phase-6-simplification` (no commit, push, merge, or rebase performed)  
**Pre-Phase-6 SQL Backup:** `/Users/nitheeshvellaiyan/.gemini/antigravity/brain/98e110c5-b915-43b9-84db-a7c02a007955/scratch/holiday_roster_dev_pre_phase6.sql` (`845K`, `47` `CREATE TABLE` statements; structural dump verified, isolated temp-DB restore blocked by `roster_migrator` privileges)

---

## 1. Summary of Completed Batches

| Batch | Scope | Decision | Outcome |
|---|---|---|---|
| Batch 1 | Dependency & Impact Audit + Review Gate | Approved | Completed in [PHASE_6_IMPLEMENTATION_IMPACT_AUDIT.md](file:///Users/nitheeshvellaiyan/Downloads/Final_Roster/docs/PHASE_6_IMPLEMENTATION_IMPACT_AUDIT.md) |
| Batch 2 | In-App Help & Onboarding | **RETIRE (code only)** | 6 exclusive files removed, 8 shared files updated, all 6 DB tables preserved untouched |
| Batch 3 | Legacy `/api/v1/**` API | **DEPRECATE (non-breaking)** | `LegacyApiDeprecationFilter` + `@Deprecated` markers + [LEGACY_API_DEPRECATION_GUIDE.md](file:///Users/nitheeshvellaiyan/Downloads/Final_Roster/docs/LEGACY_API_DEPRECATION_GUIDE.md) |
| Batch 4 | SOP 11 Data Retention | **PROPOSAL ONLY** | [SOP_11_RETENTION_POLICY_PROPOSAL.md](file:///Users/nitheeshvellaiyan/Downloads/Final_Roster/docs/SOP_11_RETENTION_POLICY_PROPOSAL.md); zero purge/archival jobs implemented |
| Batch 5 | Regression & Verification | Verified | Backend `114` run / `0` fail / `20` skipped; Frontend `27/27` pass; DB `47` tables unchanged |

---

## 2. Files Removed and Modified

### Removed Files (Batch 2 — Exclusive Help & Onboarding Functionality)
1. `src/main/java/com/holidayroster/account/web/HelpOnboardingController.java` — retired `/api/v1|v2/onboarding/progress` and `/api/v1|v2/help/articles*` endpoints.
2. `src/main/java/com/holidayroster/account/application/HelpOnboardingService.java` — retired Help article and Onboarding walkthrough service.
3. `frontend/js/features/help/help-pages.js` — retired Help Centre and article management UI pages.
4. `frontend/js/features/onboarding/onboarding-panel.js` — retired guided walkthrough modal and dashboard onboarding banner.
5. `frontend/js/api/help.js` — retired Help API client.
6. `frontend/js/api/onboarding.js` — retired Onboarding API client.

### Modified Files
- **Batch 2 (Help & Onboarding decoupling):**
  - `src/main/java/com/holidayroster/account/web/SessionController.java` — removed `HelpOnboardingService` dependency and `SessionView.onboarding` field; login, logout, password/username change, `/session/me`, CSRF, and throttling preserved.
  - `src/test/java/com/holidayroster/account/security/LoginSecurityRegressionTest.java` — updated `SessionController` constructor call and added `sessionMeWorksWithoutOnboardingData`.
  - `frontend/js/app.js` — removed `/help*` routes and `openOnboardingModal` callbacks.
  - `frontend/js/components/navigation.js` — removed `Help Centre` navigation item.
  - `frontend/js/components/shell.js` — removed `Guide` header button, `Help Centre` link, and `Restart walkthrough` button.
  - `frontend/js/features/dashboard/dashboard-page.js` — removed onboarding banner and stale `"Help Centre"` reference in empty-grid alert.
  - `frontend/js/state/session-store.js` — removed `onboarding` snapshot field and `updateOnboardingState`.
  - `frontend/js/api/mock-adapter.js` — removed mock `/help/*`, `/onboarding/*`, and walkthrough fixtures.
  - `frontend/tests/frontend.test.mjs` — updated OpenAPI/CSRF/mock-adapter tests for retired onboarding/help and added `Phase 6 Batch 2` retirement + Shift Handover preservation test.
- **Batch 3 (Legacy API deprecation):**
  - `src/main/java/com/holidayroster/shared/web/LegacyApiDeprecationFilter.java` *(new)* — `OncePerRequestFilter` on `/api/v1/**` emitting `Deprecation: true` and verified `Link: </api/v2/...>; rel="successor-version"` headers without `Sunset`.
  - `src/main/java/com/holidayroster/organization/web/OrganizationController.java` — marked `@Deprecated(since = "v2", forRemoval = false)` while preserving all contracts.
  - `src/main/java/com/holidayroster/organization/application/OrganizationService.java` — marked `createLegacyEmployee` and `updateLegacyEmployee` `@Deprecated(since = "v2", forRemoval = false)`.
  - `src/test/java/com/holidayroster/shared/web/LegacyApiDeprecationFilterTest.java` *(new)* — unit tests for dual-mapped `/api/v1` endpoints, mismatched `/api/v1/employees` & `/api/v1/teams` (no `Link`), exact `/api/v1/employees/{id}/invitations` & `role-assignments` (`Link` present), and `/api/v2` untouched.
- **Deliverables / Documentation:**
  - `docs/PHASE_6_IMPLEMENTATION_IMPACT_AUDIT.md`
  - `docs/LEGACY_API_DEPRECATION_GUIDE.md` *(new)*
  - `docs/SOP_11_RETENTION_POLICY_PROPOSAL.md` *(new)*
  - `docs/PHASE_6_IMPLEMENTATION_REPORT.md` *(new)*

---

## 3. Legacy Endpoint & Header Verification Results

Verified by `LegacyApiDeprecationFilterTest` (`4/4` passed):
- `/api/v1/holidays` (and all dual-mapped `/api/v1/**` endpoints): returns `Deprecation: true`, `Link: </api/v2/holidays>; rel="successor-version"`, and **no `Sunset` header**.
- `/api/v1/employees`, `/api/v1/employees/{id}`, `/api/v1/teams`, `/api/v1/employees/{id}/team-memberships`: returns `Deprecation: true` and **omits `Link`** because `/api/v2` differs in request/response contract (preserving `/api/v1/employees` `displayName` compatibility).
- `/api/v1/employees/{id}/invitations`, `/api/v1/employees/{id}/account-status`, `/api/v1/employees/{id}/role-assignments`, `/api/v1/authorization/roles`: returns `Deprecation: true` and verified `Link: </api/v2/...>; rel="successor-version"`.
- `/api/v2/**`: returns **neither** `Deprecation`, `Link`, nor `Sunset`.

---

## 4. Authentication & Preservation Verification

- **Authentication:** `LoginSecurityRegressionTest` (`4/4`), `AbsoluteSessionFilterTest` (`3/3`), and `InitialAdminBootstrapRunnerTest` (`7/7`) passed within `mvn clean test`, confirming login, logout, session invalidation, deactivation session expiry, password recovery lock clearing, and `/session/me` without `onboarding`.
- **Shift Handover:** Preserved completely (`HandoverController`, `HandoverService`, `HandoverReport`, `HandoverItem`, `handover-pages.js`, `api/handover.js`, `handover_report`, `handover_item` untouched and verified by frontend regression test).
- **Assignment Engine:** `SchedulingOrchestrator`, `RosterService`, `RecurringHolidayPolicy`, eligibility rules, fairness ordering, and scheduling behavior were **not** modified in Phase 6.

---

## 5. Test Execution Summary

| Suite | Command | Result | Comparison vs. Historical Baseline |
|---|---|---|---|
| Backend (`mvn clean test`) | `mvn clean test` | **114 run, 0 failures, 0 errors, 20 skipped** (`MySqlPersistenceIntegrationTest` — Docker unavailable) | Historical baseline was `109` (`+1` in `LoginSecurityRegressionTest`, `+4` in `LegacyApiDeprecationFilterTest`) |
| Frontend (`node --test`) | `node --test frontend/tests/frontend.test.mjs` | **27/27 passed, 0 failed** | Historical baseline was `26/26` (`+1` Phase 6 Batch 2 retirement & Handover check) |
| Diff hygiene | `git diff --check` | **0 issues** (exit code `0`) | Clean |

---

## 6. Database Table & Row-Count Comparison (`holiday_roster_dev`)

| Metric / Table | Pre-Phase-6 Baseline | Post-Phase-6 | Change |
|---|---:|---:|---|
| Total tables in `holiday_roster_dev` | `47` | `47` | `0` |
| `assignment` | `208` | `208` | `0` |
| `audit_event` | `87` | `87` | `0` |
| `employee` | `28` | `28` | `0` |
| `handover_item` | `0` | `0` | `0` |
| `handover_report` | `0` | `0` | `0` |
| `help_article` | `0` | `0` | `0` |
| `help_article_role` | `0` | `0` | `0` |
| `help_category` | `0` | `0` | `0` |
| `holiday` | `14` | `14` | `0` |
| `login_throttle_bucket` | `4` | `4` | `0` |
| `notification_delivery` | `861` | `861` | `0` |
| `notification_outbox` | `208` | `208` | `0` |
| `replacement_request` | `0` | `0` | `0` |
| `roster_period` | `3` | `3` | `0` |
| `roster_version` | `12` | `12` | `0` |
| `team` | `4` | `4` | `0` |
| `user_onboarding_progress` | `0` | `0` | `0` |
| `walkthrough` | `0` | `0` | `0` |
| `walkthrough_step` | `0` | `0` | `0` |

---

## 7. Known Limitations, Unresolved Risks & Git Confirmation

1. **Testcontainers MySQL suite skipped (`20` tests):** Docker Desktop is unavailable in this environment, so `MySqlPersistenceIntegrationTest` remains skipped (`20` skipped).
2. **Backup restore verification:** The pre-Phase-6 SQL dump (`845K`, `47` `CREATE TABLE` statements) is structurally complete, but isolated restore into a separate temporary database was blocked by `roster_migrator` privilege scoping (`ERROR 1044`).
3. **Database retirement for Help/Onboarding & SOP 11 purge:** All 6 `help_*`/`walkthrough*`/`user_onboarding_progress` tables and `notification_delivery` / `login_throttle_bucket` records remain untouched pending separate Product Owner approval.
4. **`docs/openapi.yaml`:** Still contains the historical `/api/v1|v2/help/*` and `/onboarding/*` path definitions and `Session.onboarding` property; `frontend.test.mjs` explicitly asserts those 6 retired operationIds are absent from `frontend/js/api`.
5. **Git confirmation:** **No `git commit`, `git push`, `git merge`, or `git rebase` was performed.** All changes remain uncommitted on branch `phase-6-simplification`.
