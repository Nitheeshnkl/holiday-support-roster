# Phase 23 — Post-Merge Verification Report

**Verification Date:** 2026-12-13  
**Repository:** `https://github.com/Nitheeshnkl/holiday-support-roster`  
**Pull Request:** `https://github.com/Nitheeshnkl/holiday-support-roster/pull/1`  
**Final Release-Readiness Recommendation:** **READY FOR PRODUCT OWNER DEPLOYMENT READINESS REVIEW (with Docker-enabled CI integration run required for full Testcontainers sign-off)**

---

## 1. PR Merge Confirmation & Commit History

- **PR State:** `closed` / `merged: true`
- **Merged At:** `2026-12-13T18:12:42Z`
- **Merge Method:** Regular Git merge commit (`merge_method: merge` — no squash, no rebase)
- **Merge Commit SHA:** `26eb24a240360392f7e139d98304669def22e671` (`26eb24a`)
- **Remote `origin/main` SHA:** `26eb24a240360392f7e139d98304669def22e671`
- **Remote `origin/phase-6-simplification` SHA:** `0370a285015278967c52bf59e2ee337349a05240` *(preserved, not deleted or rewritten)*

### All 5 Original PR Commits Preserved as Ancestors of `main`
1. `363c15c83d1d9666af1874a797c7618101eae040` — `docs: preserve roster architecture and Phase 0-5 improvements`
2. `1591c30e781a17f6895b75424be6993ec6a6154b` — `refactor: retire help onboarding and deprecate legacy API`
3. `4a9873f696d889692470da7909f296a2a9d54e833` — `docs: add Phase 6-8 validation and closure reports`
4. `26c098893ae898b608c041e12a1843e20d0f7ce2` — `fix: align handover replacement and holiday authorization`
5. `0370a285015278967c52bf59e2ee337349a05240` — `docs: clarify historical architecture baseline snapshot`

---

## 2. Local `main` Synchronization Status

- Switched to `main` and fast-forwarded cleanly (`git merge --ff-only origin/main`).
- **Local `main` HEAD:** `26eb24a240360392f7e139d98304669def22e671` *(matches `origin/main`)*.
- Verified `docs/FINAL_ARCHITECTURE_BASELINE.md` contains the `Historical Snapshot (Stage A / Pre-Phase 6)` notice.
- All local-only untracked reports (`PHASE_9`–`PHASE_21`, `PHASE_23`) remain preserved locally.

---

## 3. Post-Merge Regression Results (on `main`)

- **Backend (`mvn clean test`):** **`117` run, `0` failures, `0` errors, `20` skipped** (`BUILD SUCCESS`).
- **Frontend (`node --test frontend/tests/frontend.test.mjs`):** **`28/28` passed, `0` failed**.
- **Git Hygiene (`git diff --check`):** Clean (`0` issues).
- **Docker Integration Tests (`MySqlPersistenceIntegrationTest` — `20` tests):** **BLOCKED** locally because the Docker daemon is unavailable (`DOCKER_UNAVAILABLE`). Required CI command: `mvn test -Dtest=MySqlPersistenceIntegrationTest`.

---

## 4. Database, Migration & Functionality Safety (`holiday_roster_dev`)

- **Total Tables:** `47` (unchanged; zero unapproved Flyway migrations).
- **Exact `SELECT COUNT(*)` Verification:**
  - `employee`: `28`, `team`: `4`, `holiday`: `15`, `roster_period`: `3`, `roster_version`: `13`, `assignment`: `208` *(published roster history 100% preserved)*
  - `audit_event`: `87`, `notification_outbox`: `208`, `notification_delivery`: `1143`, `login_throttle_bucket`: `5`
  - `handover_report`: `0`, `handover_item`: `0`
  - `help_category`: `1`, `help_article`: `0`, `help_article_role`: `0`, `walkthrough`: `0`, `walkthrough_step`: `0`, `user_onboarding_progress`: `0` *(all 6 Help/Onboarding tables preserved)*
- **Functionality Confirmed Intact:** Shift Handover (`TEAM_LEAD` & `MEMBER` only), Replacement approval (`MANAGER`-only), Help/Onboarding code retired, Legacy `/api/v1/**` operational with deprecation headers, SOP 11 proposal-only, and Assignment Engine / `RecurringHolidayPolicy` unchanged.

---

## 5. Remaining Limitations

1. `20` `MySqlPersistenceIntegrationTest` tests remain **BLOCKED** locally without Docker (`mvn test -Dtest=MySqlPersistenceIntegrationTest` required in Docker-enabled CI).
2. Pre-Phase-6 SQL backup restore requires DBA privileges (`roster_migrator` returned `ERROR 1044`).
3. Fresh-database `INITIAL_ADMIN_EMAIL` bootstrap was not independently verified on an empty DB.
4. `GET /api/v2/duty-history` without `dimension` returns `500` instead of `400`.
5. `dev_admin /audit` renders `null` for a nullable audit field (pre-existing, non-blocking).
