# Phase 24 — Production Deployment Readiness Assessment

**Assessment Date:** 2026-12-13  
**Repository:** `https://github.com/Nitheeshnkl/holiday-support-roster`  
**Branch / HEAD:** `main` at `26eb24a240360392f7e139d98304669def22e671` (`26eb24a`)  
**Mode:** Strictly read-only (no deployment, no production DB operations, no code/config edits)  
**Final Recommendation:** **CONDITIONALLY READY — SPECIFIC PREREQUISITES REQUIRED**

---

## 1. Git & Release Baseline

- **Current Branch:** `main`
- **Current HEAD:** `26eb24a240360392f7e139d98304669def22e671` (Merge PR #1)
- **Ancestors Preserved:** All 5 PR #1 commits (`363c15c`, `1591c30`, `4a9873f`, `26c0988`, `0370a28`) are ancestors of `main`.
- **Working Tree:** Zero tracked modifications; only local-only Phase 9–24 reports exist untracked in `docs/`.

---

## 2. Production Configuration Audit (`application.yaml` & `.env.example`)

- **Runtime Stack:** Java `26` (`maven.compiler.release=26`), Spring Boot `4.2.0`, MySQL `9.7` (`com.mysql.cj.jdbc.Driver`, UTC JDBC timezone), Vanilla ES6+ SPA (`frontend/`).
- **Required Environment Variables (names only; never expose values):**
  - **Database Runtime:** `DB_URL`, `DB_APP_USERNAME`, `DB_APP_PASSWORD`, optional `DB_POOL_MAX_SIZE` (`10`), `DB_POOL_MIN_IDLE` (`2`).
  - **Flyway Migration Account (separate DDL user):** `DB_MIGRATION_URL` (defaults to `DB_URL`), `DB_MIGRATION_USERNAME`, `DB_MIGRATION_PASSWORD`.
  - **Security & Session:** `LOGIN_THROTTLE_HMAC_SECRET` (random ≥ 32-byte secret shared across instances), `SESSION_COOKIE_SECURE` (defaults to `true`), `ORGANIZATION_TIMEZONE` (e.g. `Asia/Kolkata`), `APP_PUBLIC_BASE_URL`.
  - **Mail / Notifications:** `EMAIL_PROVIDER` (`smtp`), `EMAIL_HOST`, `EMAIL_PORT` (`587`), `EMAIL_USERNAME`, `EMAIL_PASSWORD`, `EMAIL_FROM`, `EMAIL_FROM_NAME`, `EMAIL_SMTP_AUTH` (`true`), `EMAIL_SECURE` (`false`/`true` per TLS), `INVITATION_TOKEN_EXPIRY` (`86400`).
  - **Profile Guard:** **Do NOT set `SPRING_PROFILES_ACTIVE=local` in production** (`application-local.yaml` sets `cookie.secure: false` and enables `dev` demo accounts).
- **Session, Cookie, CSRF & Actuator:**
  - `server.servlet.session.timeout: 30m`, `security.session.absolute-timeout: 12h`, `cookie.http-only: true`, `cookie.secure: true` (default), `cookie.same-site: lax`.
  - CSRF protection enforced via `CsrfTokenController` + Spring Security `CsrfFilter`.
  - Actuator exposes `health` only (`show-details: never`, liveness/readiness probes enabled).
- **Background Worker:** `NotificationDeliveryWorker` (`@Scheduled`) processes `notification_outbox` asynchronously; email failures never roll back roster operations.

---

## 3. Database Deployment Readiness, Backup/Restore & Fresh Bootstrap

- **Flyway Migrations (`V1`–`V31`):** All `31` migration scripts exist in `src/main/resources/db/migration/`, ordered `V1`–`V31`, and `flyway_schema_history` in `holiday_roster_dev` records `31` applied migrations with `31` successes (`SUM(success) = 31`).
- **Schema Safety:** `spring.jpa.hibernate.ddl-auto: validate`, `spring.flyway.validate-on-migrate: true`, `clean-disabled: true`, `app.sql.init.mode: never`. All `47` tables and published roster history remain intact.
- **Backup & Restore Status (`NOT VERIFIED / DBA PREREQUISITE`):**
  - Earlier restore check into `holiday_roster_backup_verify` failed with `ERROR 1044` because `roster_migrator` is scoped solely to `holiday_roster_dev`.
  - **Required DBA Privileges for Backup/Restore:** `SELECT`, `LOCK TABLES` (or `PROCESS` / `BACKUP_ADMIN` for `--single-transaction`), `CREATE`, `DROP`, `INSERT`, `ALTER`, `REFERENCES` on the target/staging database.
  - **Backup Command:** `mysqldump --single-transaction --routines --triggers -h <host> -u <dba_user> -p <db_name> > pre_deploy_backup.sql`
  - **Restore Verification Command (isolated staging DB):** `mysql -h <host> -u <dba_user> -p -e "CREATE DATABASE <verify_db>;" && mysql -h <host> -u <dba_user> -p <verify_db> < pre_deploy_backup.sql` followed by `SELECT COUNT(*)` verification against critical tables.
- **Fresh Database Bootstrap (`BLOCKED` / Untested):**
  - `INITIAL_ADMIN_EMAIL` bootstrap (`InitialAdminBootstrapRunner`) was not tested against an empty database (`holiday_roster_dev` already contains active `user_account` rows).
  - **Safe Test Procedure (disposable DB only):** Provision a separate empty schema (e.g. `holiday_roster_bootstrap_test`), point `DB_URL`/`DB_MIGRATION_URL` to it with `APP_BOOTSTRAP_ADMIN_ENABLED=true` and `INITIAL_ADMIN_*` set, verify startup + initial admin login, then drop the disposable schema.

---

## 4. Docker Integration Tests (`BLOCKED`)

- **Docker Availability:** `DOCKER_UNAVAILABLE` (Docker daemon is not running in this environment).
- **Status:** **`MySqlPersistenceIntegrationTest` (`20` tests) — `BLOCKED`**.
- **Required CI Command:** `mvn test -Dtest=MySqlPersistenceIntegrationTest` (requires Docker daemon / Testcontainers runtime).

---

## 5. Known Defect Assessment

| # | Known Issue | Classification | Notes |
|---|---|---|---|
| 1 | `GET /api/v2/duty-history` without `dimension` returns `500` instead of `400` | **Pre-deployment recommended fix** *(non-blocking)* | UI always sends `dimension`; add `@ExceptionHandler(MissingServletRequestParameterException.class)` in `ApiExceptionHandler` in a follow-up patch. |
| 2 | `dev_admin /audit` renders `null` for a nullable audit field | **Accepted limitation** *(pre-existing, non-blocking)* | UI table fallback improvement can be scheduled post-release. |
| 3 | Backup restoration requires DBA privileges (`ERROR 1044` for `roster_migrator`) | **Operational prerequisite** | DBA/Ops must execute pre-deployment backup and isolated restore verification before production cutover. |
| 4 | Fresh database `INITIAL_ADMIN_EMAIL` bootstrap unverified live | **Operational prerequisite** | Verify against an empty staging/disposable DB before first-time production provisioning (or seed initial admin via DBA runbook). |
| 5 | `20` `MySqlPersistenceIntegrationTest` tests skipped (`DOCKER_UNAVAILABLE`) | **Operational prerequisite** | Run `mvn test -Dtest=MySqlPersistenceIntegrationTest` in Docker-enabled CI before production release sign-off. |

---

## 6. Functional & Security Release Review (`VERIFIED`)

- All four role permission sets preserved; Shift Handover restricted to `TEAM_LEAD` and `MEMBER`; Replacement approval/rejection restricted to `MANAGER` only; Assignment Engine, fairness rules, and `RecurringHolidayPolicy` unchanged; published roster history preserved; Legacy `/api/v1/**` operational with deprecation headers; Help/Onboarding code retired with all 6 DB tables preserved; SOP 11 remains proposal-only.

---

## 7. Proposed Deployment & Rollback Runbook (Not Executed)

1. **Pre-Deployment Checks:** Confirm `main` SHA (`26eb24a240360392f7e139d98304669def22e671`), CI test pass (including `MySqlPersistenceIntegrationTest`), and maintenance window.
2. **Backup & Restore Verification:** Take pre-deployment `mysqldump` with DBA credentials and verify restore on an isolated staging schema.
3. **Environment Variable Validation:** Verify `SPRING_PROFILES_ACTIVE` is NOT `local`, `SESSION_COOKIE_SECURE=true`, `LOGIN_THROTTLE_HMAC_SECRET` is ≥ 32 bytes, `DB_APP_*` has least-privilege DML only, and SMTP credentials are valid.
4. **Database Migration:** Run Flyway (`V1`–`V31`) using `DB_MIGRATION_USERNAME`; confirm `flyway_schema_history` shows `success=1` for all rows.
5. **Backend Deployment:** Deploy Spring Boot JAR (`mvn clean package -DskipTests`), verify `/actuator/health` returns `200 UP` (no `5xx` or Flyway validation errors).
6. **Frontend Deployment:** Deploy `frontend/` static assets behind HTTPS reverse proxy routing `/api/**` to backend `:8080` with matching origin/CSRF headers.
7. **Authentication & Role Smoke Tests:** Verify CSRF, login/logout, invalid password (`401`), Handover (`TEAM_LEAD`/`MEMBER` `200`; `ADMIN`/`MANAGER` `403`), Replacement approval (`MANAGER` only), and `/api/v1/**` `Deprecation: true` headers.
8. **Roster, Holiday & Worker Health:** Verify existing holidays, recurring Jan 2027 dates, published rosters, and `NotificationDeliveryWorker` logs.
9. **Rollback Plan:**
   - *Triggers:* Health probe failure, Flyway validation error, auth/RBAC regression, or `5xx` spike.
   - *Application Rollback:* Stop new backend/frontend instances and redeploy previous stable artifact pointing to compatible schema.
   - *Database Recovery:* Since `V1`–`V31` are additive/already applied on `holiday_roster_dev`, only restore `pre_deploy_backup.sql` via DBA if an unapproved or corrupted state occurred.

---

## 8. Final Recommendation

**CONDITIONALLY READY — SPECIFIC PREREQUISITES REQUIRED**

**Prerequisites before production cutover:**
1. Execute `mvn test -Dtest=MySqlPersistenceIntegrationTest` in a Docker-enabled CI environment.
2. Perform a DBA-privileged `mysqldump` backup and isolated staging restore verification.
3. Verify production environment variables (`SPRING_PROFILES_ACTIVE` != `local`, `SESSION_COOKIE_SECURE=true`, `LOGIN_THROTTLE_HMAC_SECRET`, SMTP) and, if deploying to an empty DB, verify `INITIAL_ADMIN_EMAIL` bootstrap on a disposable DB first.
