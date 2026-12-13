# Phase 18 — GitHub Feature-Branch Release Report

**Release Date:** 2026-12-13  
**Remote Repository:** `https://github.com/Nitheeshnkl/holiday-support-roster.git`  
**Feature Branch:** `phase-6-simplification` (tracking `origin/phase-6-simplification`)  
**Pull Request URL:** `https://github.com/Nitheeshnkl/holiday-support-roster/pull/new/phase-6-simplification`

---

## 1. Commit Hashes & Pushed History

| # | Short Hash | Full Hash | Commit Message |
|---|---|---|---|
| 1 | `363c15c` | `363c15c83d1d9666af1874a797c7618101eae040` | `docs: preserve roster architecture and Phase 0-5 improvements` |
| 2 | `1591c30` | `1591c30e781a17f6895b75424be6993ec6a6154b` | `refactor: retire help onboarding and deprecate legacy API` |
| 3 | `4a9873f` | `4a9873f696d889692470da7909f296a2a9d54e833` | `docs: add Phase 6-8 validation and closure reports` |
| 4 | `26c0988` | `26c098893ae898b608c041e12a1843e20d0f7ce2` | `fix: align handover replacement and holiday authorization` |

- **Final Local HEAD (`git rev-parse HEAD`):** `26c098893ae898b608c041e12a1843e20d0f7ce2`
- **Remote Feature-Branch HEAD (`git ls-remote origin refs/heads/phase-6-simplification`):** `26c098893ae898b608c041e12a1843e20d0f7ce2` *(exact match)*
- **`main` Branch Confirmation (`git ls-remote origin refs/heads/main`):** `6ddd8ae1f78931dc5f5a5e89570c4019fd54e833` *(unchanged; not modified or merged)*

---

## 2. Post-Commit Validation Results (Executed Before Push)

- **Backend (`mvn clean test`):** **`117` run, `0` failures, `0` errors, `20` skipped** (`MySqlPersistenceIntegrationTest` skipped — Docker Desktop unavailable). All `Phase14AuthorizationAlignmentTest` tests passed.
- **Frontend (`node --test frontend/tests/frontend.test.mjs`):** **`28/28` passed, `0` failed**.
- **Diff Hygiene (`git diff --check`):** Clean (`0` issues).

---

## 3. Remaining Known Limitations

1. `20` MySQL Testcontainers integration tests (`MySqlPersistenceIntegrationTest`) remain skipped until run in a Docker-enabled environment.
2. Pre-Phase-6 SQL backup restore verification requires DBA/root MySQL privileges (`roster_migrator` returned `ERROR 1044`).
3. Fresh-database `INITIAL_ADMIN_EMAIL` bootstrap was not exercised on an empty DB (`dev_admin` active).
4. `GET /api/v2/duty-history` without `dimension` returns `500` instead of `400` (`ApiExceptionHandler` catch-all).
5. `dev_admin /audit` page may render `null` for a nullable audit field (pre-existing, non-blocking).

---

## 4. Final Git Working-Tree Status

- All tracked source, test, and Phase 0–8/14 files are committed and pushed on `origin/phase-6-simplification`.
- Only the local Phase 9–18 untracked reports remain in `docs/` (`PHASE_9_LOCAL_COMMIT_REPORT.md`, `PHASE_10_POST_COMMIT_VALIDATION_REPORT.md`, `PHASE_11_GITHUB_SYNC_AUDIT.md`, `PHASE_13_READ_ONLY_DEFECT_INVESTIGATION.md`, `PHASE_14_IMPLEMENTATION_REPORT.md`, `PHASE_15_READ_ONLY_IMPLEMENTATION_AUDIT.md`, `PHASE_16_FINAL_REGRESSION_REPORT.md`, `PHASE_18_GITHUB_RELEASE_REPORT.md`).
