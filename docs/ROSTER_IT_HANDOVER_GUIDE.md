# Holiday Support Roster — Internal IT Handover Guide

---

## 1. Prerequisites & Technology Stack

- **Java:** JDK 26 (`java -version`)
- **Maven:** Wrapper or Maven 3.9+ (`mvn -version`)
- **Node.js:** v24+ (`node -v`, for frontend dev proxy & `node --test`)
- **Database:** MySQL 8.x / 9.x (`holiday_roster_dev`)
- **Stack:** Spring Boot `4.2.0`, Flyway, Spring Security (session cookies + CSRF), Vanilla ES6+ SPA

---

## 2. Environment Configuration (`.env`)

Copy `.env.example` to `.env` and supply environment-specific values (never commit `.env`):

- **Database:** `DB_URL`, `DB_APP_USERNAME`, `DB_APP_PASSWORD`, `DB_MIGRATION_URL`, `DB_MIGRATION_USERNAME`, `DB_MIGRATION_PASSWORD`
- **Security:** `LOGIN_THROTTLE_HMAC_SECRET` (minimum 32 random bytes), `SESSION_COOKIE_SECURE` (`false` for local HTTP, `true` behind HTTPS)
- **Organization:** `ORGANIZATION_TIMEZONE` (e.g. `Asia/Kolkata` or `UTC`)
- **Local Dev Demo Accounts (local profile only):** `APP_DEV_TEST_ACCOUNTS_ENABLED=true`, `DEV_TEST_ACCOUNTS_PASSWORD`
- **Email (SMTP):** `EMAIL_HOST`, `EMAIL_PORT`, `EMAIL_USERNAME`, `EMAIL_PASSWORD`, `EMAIL_FROM`, `EMAIL_FROM_NAME`, `EMAIL_PROVIDER` (`smtp` or `mailtrap`), `EMAIL_SMTP_AUTH`, `EMAIL_SECURE`, `APP_PUBLIC_BASE_URL`

---

## 3. Database Setup & Flyway Migrations

1. Create database `holiday_roster_dev` in MySQL and grant runtime DML (`SELECT, INSERT, UPDATE`) to `DB_APP_USERNAME` and schema DDL to `DB_MIGRATION_USERNAME`.
2. Migrations (`src/main/resources/db/migration/V1`–`V31`) run automatically on Spring Boot startup (`spring.flyway.validate-on-migrate=true`, `clean-disabled=true`).
3. **Never** edit applied migration files or delete rows from `flyway_schema_history`. Add new schema changes as `V32__<description>.sql`.

---

## 4. Build, Startup & Test Commands

- **Start Backend (`:8080`):**
  ```bash
  set -a && source .env && set +a
  export DB_MIGRATION_URL="$DB_URL"
  ./scripts/start-backend-local.sh
  ```
  Verify health: `curl -i http://127.0.0.1:8080/actuator/health` (`HTTP 200`, `"status":"UP"`).
- **Start Frontend (`:4174`):**
  ```bash
  PORT=4174 BACKEND_URL=http://127.0.0.1:8080 node frontend/dev-preview.mjs
  ```
  Open `http://localhost:4174` (do **not** use `?mock=1` for real testing).
- **Build & Backend Tests:**
  ```bash
  mvn clean test
  ```
  *(Note: `MySqlPersistenceIntegrationTest` requires Docker Desktop running for Testcontainers; it skips gracefully when Docker is unavailable.)*
- **Frontend Tests:**
  ```bash
  node --test frontend/tests/frontend.test.mjs
  ```

---

## 5. Roles & Core Business Workflows

| Role | Primary Responsibilities |
|---|---|
| **`ADMIN`** | Employee & team administration, bulk employee CSV import, holiday management, approval authority grants, system settings. **Excluded from duty assignment.** |
| **`MANAGER`** | Roster period creation, reconciliation, manual/automatic assignment review, replacement approvals, availability approvals. **Excluded from duty assignment.** |
| **`TEAM_LEAD`** | Team calendar & assignment visibility, team-scoped duties, eligible for holiday rotation. |
| **`MEMBER`** | Personal calendar, My Assignments, availability declarations, replacement requests, handover notes. |

### Key Workflows
1. **Employee Onboarding & Bulk Import:** `/employees` → **Bulk import CSV** → download template (`/api/v2/employees/import-template`) → **Preview CSV** (validates `rotation_eligible`, `team_code`, and auto-aligns blank `team_membership_start_date` to team start date) → **Confirm & import**.
2. **Holiday Management & Office Weekend Policy:** `/holidays` & `/holidays/new`. Under `RecurringHolidayPolicy`, **every Sunday, 2nd Saturday, and 4th Saturday** are recurring holidays; **1st, 3rd, and 5th Saturdays** and Monday–Friday are working days unless explicitly configured.
3. **Roster Period Creation & Reconciliation:** `/roster` auto-generates unique `RP-YYYYMM-NNN` codes, validates non-overlapping dates (identifying conflicting periods), excludes holidays already linked elsewhere, syncs recurring weekends, preserves valid existing assignments during **Reconcile Existing Holidays**, and publishes gap-free versions.
4. **Manual Assignment & "Why assigned?":** `/holidays/new` (`MANUAL` mode) preserves multi-team selections across filters and excludes `ADMIN`/`MANAGER`/inactive/ineligible staff. On `/roster/:periodId`, **"Why assigned?"** shows persisted decision reasons (`assignment_decision_explanation`).
5. **Replacement Workflow:** Employees submit requests for today/future `PUBLISHED` `PRIMARY` duties on `/replacements/new`; Managers approve/reject on `/replacements`, immediately promoting the designated eligible Standby to `PRIMARY` and enqueuing notifications.
6. **Notifications:** Stored in `notification_outbox` (in-app notifications work immediately; SMTP delivery retries 5 times via `NotificationDeliveryWorker` with backoff 1m–12h).

---

## 6. Backup, Recovery, Logging & Troubleshooting

- **Backups:** Take daily `mysqldump --single-transaction --routines --triggers holiday_roster_dev` before any Flyway upgrade.
- **Logs:** Spring Boot logs structured auth/CSRF/session events via `AuthenticationDiagnosticLogger` (`correlationId` included in `ApiError` responses).
- **Common Issues:**
  - *401 on login:* Verify `dev_admin` / `DEV_TEST_ACCOUNTS_PASSWORD` in `.env` (local profile) or `login_throttle_bucket` lockouts.
  - *Employee missing from manual/auto assignment:* Verify `employee.status = ACTIVE`, `rotation_eligible_from <= date <= rotation_eligible_to`, and role is not `ADMIN` or `MANAGER`.
  - *Email not sent:* Check `notification_delivery.failure_code` (`EMAIL_UNCONFIGURED` means `EMAIL_HOST`/`EMAIL_FROM` are missing in `.env`).

---

## 7. Production Deployment Checklist

- [ ] Set `SESSION_COOKIE_SECURE=true` behind HTTPS reverse proxy.
- [ ] Set `APP_DEV_TEST_ACCOUNTS_ENABLED=false` (and do not activate the `local` Spring profile) and `APP_BOOTSTRAP_ADMIN_ENABLED=false` after initial admin provisioning.
- [ ] Configure dedicated `DB_APP_USERNAME` (DML only) and `DB_MIGRATION_USERNAME` (DDL) accounts.
- [ ] Generate a unique 32+ byte `LOGIN_THROTTLE_HMAC_SECRET`.
- [ ] Configure production SMTP (`EMAIL_HOST`, `EMAIL_PORT`, `EMAIL_USERNAME`, `EMAIL_PASSWORD`, `EMAIL_FROM`).
- [ ] Verify `/actuator/health` returns `UP` and Flyway reports `V31` applied.
