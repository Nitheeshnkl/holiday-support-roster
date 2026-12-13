# Phase 25 — Production Deployment Prerequisite Closure Report

**Date:** 2026-12-13  
**Branch / HEAD:** `main` at `26eb24a240360392f7e139d98304669def22e671` (`26eb24a`)  
**Mode:** Verification and operational planning only (no deployment, no code/config edits, no production DB operations)  
**Final Recommendation:** **CONDITIONALLY READY**

---

## 1. Docker-Enabled MySQL Integration Tests (`BLOCKED`)

- **Environment Checked:** Local macOS workspace (both sandboxed and unsandboxed `docker info` checks).
- **Docker Status:** `DOCKER_UNAVAILABLE` (Docker daemon is not running; no external Docker-enabled CI runner is connected to this workspace).
- **Required Command:** `mvn test -Dtest=MySqlPersistenceIntegrationTest`
- **Result:** **`20` tests — `BLOCKED`** (not executed locally; **not** claimed as passed).
- **Action Required Before Production Cutover:** Execute `mvn test -Dtest=MySqlPersistenceIntegrationTest` in a Docker-enabled CI/staging runner (`0` failures, `0` errors, `0` skipped required).

---

## 2. DBA Backup & Restore Verification (`BLOCKED` — Operational Prerequisite)

- **Workspace Privilege Reality:** `roster_migrator` is scoped solely to `holiday_roster_dev` (`CREATE DATABASE holiday_roster_backup_verify` returned `ERROR 1044` in Phase 6). No DBA/root MySQL account is available in this workspace.
- **Status:** **`BLOCKED`** pending authorized DBA execution.
- **Required DBA Procedure:**
  1. Confirm DBA privileges (`SELECT`, `LOCK TABLES` / `BACKUP_ADMIN`, `CREATE`, `DROP`, `INSERT`, `ALTER`, `REFERENCES`).
  2. Take authorized pre-deployment backup:
     `mysqldump --single-transaction --routines --triggers -h <host> -u <dba_user> -p <prod_db> > pre_deploy_backup.sql`
  3. Restore into an isolated verification schema (`<verify_db>`) and verify `47` tables + exact `SELECT COUNT(*)` for `employee`, `team`, `holiday`, `roster_period`, `roster_version`, `assignment`, `audit_event`, and `flyway_schema_history`.

---

## 3. Fresh Database Bootstrap Verification (`BLOCKED` — Operational Prerequisite)

- **Status:** **`BLOCKED`** live because `CREATE DATABASE` for a disposable isolated schema requires DBA privileges (`holiday_roster_dev` must **never** be used as a disposable test DB).
- **Unit Test Evidence (distinct from live DB):** `InitialAdminBootstrapRunnerTest` (`7/7` passed in `mvn clean test`), verifying admin bootstrap logic and non-local DB URL safeguards.
- **Action Required (if provisioning a brand-new empty production DB):** Run against a disposable empty schema with `APP_BOOTSTRAP_ADMIN_ENABLED=true` and `INITIAL_ADMIN_*` set, verify initial admin login, disable `APP_BOOTSTRAP_ADMIN_ENABLED`, and drop the disposable schema.

---

## 4. Production Configuration Checklist (Verified Against `application.yaml` & `.env.example`)

| # | Configuration Item | Expected Production State | Verified Source Default |
|---|---|---|---|
| 1 | `SPRING_PROFILES_ACTIVE` | **Must NOT be `local`** | `application-local.yaml` only loads when `local` is active |
| 2 | `SESSION_COOKIE_SECURE` | `true` | `true` (`application.yaml:69`) |
| 3 | `LOGIN_THROTTLE_HMAC_SECRET` | Random ≥ 32-byte secret shared across instances | Env-injected (`application.yaml:77`) |
| 4 | Runtime DB credentials (`DB_URL`, `DB_APP_USERNAME`, `DB_APP_PASSWORD`) | Least-privilege DML only (no DDL, no `DELETE`) | Separate from Flyway (`application.yaml:16-19, 109-117`) |
| 5 | Migration DB credentials (`DB_MIGRATION_URL`, `DB_MIGRATION_USERNAME`, `DB_MIGRATION_PASSWORD`) | Separate DDL-owning account for Flyway only | Separate Flyway block (`application.yaml:24-28`) |
| 6 | SMTP (`EMAIL_HOST`, `EMAIL_PORT`, `EMAIL_USERNAME`, `EMAIL_PASSWORD`, `EMAIL_FROM`, `EMAIL_SMTP_AUTH`, `EMAIL_SECURE`) | Valid production SMTP relay | Env-injected (`application.yaml:4-14, 43-46`) |
| 7 | `APP_PUBLIC_BASE_URL` | Exact HTTPS production URL | Env-injected (`application.yaml:42`) |
| 8 | HTTPS Reverse Proxy | TLS termination forwarding `Host` / `X-Forwarded-*` | Required for `SESSION_COOKIE_SECURE=true` |
| 9 | CSRF & Cookie Settings | `http-only: true`, `same-site: lax`, CSRF active | `application.yaml:67-70` + `SecurityConfiguration` |
| 10 | Actuator Exposure | `health` only, `show-details: never`, probes enabled | `application.yaml:91-107` |
| 11 | Logging & Monitoring | `org.springframework.security: INFO`, correlation IDs (`X-Correlation-ID`) | `application.yaml:119-121` + `CorrelationIdFilter` |

---

## 5. Database Rollback Compatibility Review (`V1`–`V31`)

- **Schema Parity:** Zero new Flyway migrations were added in Phases 6–25 (`V1`–`V31` are already applied on `holiday_roster_dev`, `31/31` successes).
- **Backward Compatibility Notes:**
  - `V31__create_assignment_explanation.sql` is additive (new `assignment_decision_explanation` table); an older build without `AssignmentExplanation` still passes `ddl-auto: validate` against `V31`, though it will not populate new explanation rows.
  - `V30__allow_availability_decision_statuses.sql` widens `ck_availability_status` to include `PENDING`, `APPROVED`, `REJECTED`; rolling back to a pre-`V30` build while `PENDING`/`APPROVED`/`REJECTED` rows exist would fail Java enum deserialization.
  - **Recovery Strategy:** Because `ddl-auto=validate` and Flyway `clean-disabled=true` forbid ad-hoc schema downgrades, rollback of application binaries is safe within the `V31`-compatible baseline; if data corruption or post-deployment writes must be undone, stop writes (maintenance mode) and restore the DBA-verified `pre_deploy_backup.sql` snapshot.

---

## 6. Known Defects Reassessment

| Defect | Current Status | Deployment Blocker? |
|---|---|---|
| `GET /api/v2/duty-history` without `dimension` returns `500` instead of `400` | Unchanged (UI always supplies `dimension`) | **No** (pre-deployment/post-release recommended fix) |
| `dev_admin /audit` renders `null` for a nullable audit field | Unchanged (pre-existing) | **No** (accepted limitation) |

---

## 7. Outstanding Operational Blockers

1. **Docker `MySqlPersistenceIntegrationTest` (`20` tests):** `BLOCKED` locally; must pass in Docker-enabled CI.
2. **DBA Backup & Isolated Restore Verification:** `BLOCKED` locally; must be executed by DBA before cutover.
3. **Fresh-DB `INITIAL_ADMIN_EMAIL` Bootstrap:** `BLOCKED` locally; must be executed by DBA/Ops on a disposable empty DB if provisioning a fresh production database.
