# Roster — Local Development, Testing & MySQL Workbench Guide

## 1. Prerequisites & Versions
- **Java:** JDK 25 (`pom.xml` `<java.version>25</java.version>`)
- **Maven:** `mvn` (or Maven wrapper)
- **Node.js:** v20+ / v24.5.0 (for `frontend/dev-preview.mjs` and `frontend/tests/frontend.test.mjs`)
- **Database:** MySQL 9.x running locally on `127.0.0.1:3306`

## 2. Environment Variables (`.env`)
Copy `.env.example` to `.env` in the repository root and populate your local values (never commit `.env`):
```env
SPRING_PROFILES_ACTIVE=local
DB_URL=jdbc:mysql://localhost:3306/holiday_roster_dev
DB_APP_USERNAME=roster_app
DB_APP_PASSWORD=<your-local-app-password>
DB_MIGRATION_USERNAME=roster_migrator
DB_MIGRATION_PASSWORD=<your-local-migrator-password>
ORGANIZATION_TIMEZONE=Asia/Kolkata
LOGIN_THROTTLE_HMAC_SECRET=<64-hex-char-secret>
SESSION_COOKIE_SECURE=false
INITIAL_ADMIN_USERNAME=<local-admin-username>
INITIAL_ADMIN_EMAIL=<local-admin-email>
INITIAL_ADMIN_PASSWORD=<12-to-72-byte-password>
INITIAL_ADMIN_NAME=<local-admin-display-name>
APP_BOOTSTRAP_ADMIN_ENABLED=false
EMAIL_PROVIDER=mailtrap
EMAIL_HOST=sandbox.smtp.mailtrap.io
EMAIL_PORT=2525
EMAIL_USERNAME=<mailtrap-sandbox-username>
EMAIL_PASSWORD=<mailtrap-sandbox-password>
EMAIL_FROM=no-reply@example.com
EMAIL_FROM_NAME=Holiday Roster
EMAIL_SECURE=false
APP_PUBLIC_BASE_URL=http://localhost:4174
INVITATION_TOKEN_EXPIRY=86400
```

Use `EMAIL_PROVIDER=smtp` with `EMAIL_HOST`, `EMAIL_PORT`, `EMAIL_USERNAME`, and `EMAIL_PASSWORD` for production SMTP later. Mailtrap values must come from the Mailtrap Email Sandbox inbox, never from source control.

## 3. Starting the Application in Dev Mode (2 Terminals)

### Terminal 1 — Backend (Spring Boot + Flyway Migrations on port 8080)
```bash
./scripts/start-backend-local.sh
```
Flyway automatically applies all migrations (`V1` through `V27`) on startup.

### Terminal 2 — Frontend Dev Proxy (port 4174)
```bash
PORT=4174 BACKEND_URL=http://127.0.0.1:8080 node frontend/dev-preview.mjs
```

### Local URLs
- **Web App:** `http://localhost:4174`
- **Login:** `http://localhost:4174/login`
- **Backend Health:** `http://localhost:4174/actuator/health`

## 4. Running Automated Tests
```bash
# Backend unit, WebMvc, and MySQL integration tests
mvn test

# Frontend unit & contract tests (18 tests)
node frontend/tests/frontend.test.mjs
```

## 5. Tracing Correlation IDs & Backend Logs
- Every API error includes a `correlationId` (e.g., `6c727980-412f-476f-8a25-94e23589f2f8`).
- `CorrelationIdFilter` attaches `correlationId` to Spring Boot's log MDC and response header `X-Correlation-Id`.
- Look up any correlation ID in the **Terminal 1** Spring Boot console output, or in `audit_event.correlation_id` in MySQL.

---

## 6. MySQL Workbench Connection & Verified SQL Queries

- **Hostname:** `127.0.0.1`
- **Port:** `3306`
- **Default Schema:** `holiday_roster_dev`
- **Username:** `roster_migrator` (full read/inspect) or `roster_app` (runtime app user)

### Employees & Roles (One Active Role Per Account)
```sql
SELECT e.id AS employee_id, e.employee_code, e.display_name, e.work_email, e.status AS employee_status,
       ua.username, ua.account_status, r.role_code, ura.valid_from, ura.valid_to
FROM employee e
JOIN user_account ua ON ua.employee_id = e.id
LEFT JOIN user_role_assignment ura ON ura.user_account_id = ua.id
  AND (ura.valid_to IS NULL OR ura.valid_to >= CURDATE())
LEFT JOIN app_role r ON r.id = ura.role_id
ORDER BY e.id;
```

### Teams, Memberships & Team Leads
```sql
SELECT t.id AS team_id, t.team_code, t.team_name, t.status AS team_status,
       e.display_name AS member_name, tm.valid_from, tm.valid_to, tm.status AS membership_status
FROM team t
LEFT JOIN team_membership tm ON tm.team_id = t.id
LEFT JOIN employee e ON e.id = tm.employee_id
ORDER BY t.id, e.display_name;

SELECT t.team_code, t.team_name, e.display_name AS team_lead, tla.valid_from, tla.valid_to
FROM team_lead_assignment tla
JOIN team t ON t.id = tla.team_id
JOIN employee e ON e.id = tla.employee_id
ORDER BY t.id, tla.valid_from DESC;
```

### Holidays & Roster Period Associations
```sql
SELECT id, holiday_name, holiday_date, description, category, primary_count, standby_count, status
FROM holiday
ORDER BY holiday_date;

SELECT rp.id AS period_id, rp.period_code, rp.period_name, rp.start_date, rp.end_date, rp.period_status,
       h.id AS holiday_id, h.holiday_name, h.holiday_date, h.primary_count, h.standby_count
FROM roster_period rp
LEFT JOIN roster_period_holiday rph ON rph.roster_period_id = rp.id
LEFT JOIN holiday h ON h.id = rph.holiday_id
ORDER BY rp.start_date, h.holiday_date;
```

### Assignments (Who Is Assigned to Each Holiday)
```sql
SELECT rp.period_code, rv.version_number, rv.version_status,
       h.holiday_date, h.holiday_name, rs.slot_type, rs.slot_number,
       e.employee_code, e.display_name, a.assignment_origin, a.assignment_status
FROM assignment a
JOIN roster_slot rs ON rs.id = a.roster_slot_id
JOIN roster_version rv ON rv.id = a.roster_version_id
JOIN roster_period rp ON rp.id = rv.roster_period_id
JOIN holiday h ON h.id = a.holiday_id
JOIN employee e ON e.id = a.employee_id
ORDER BY rp.id, rv.version_number, h.holiday_date, rs.slot_type, rs.slot_number;
```

### Availability, Standby, Replacements & Audit Logs
```sql
SELECT ar.id, e.display_name, ar.availability_type, ar.start_date, ar.end_date, ar.status, ar.recorded_by_user_account_id
FROM availability_record ar JOIN employee e ON e.id = ar.employee_id ORDER BY ar.start_date DESC;

SELECT sa.id, sa.standby_assignment_id, sa.primary_assignment_id, sa.activation_reason, sa.activated_at_utc
FROM standby_activation sa ORDER BY sa.id DESC;

SELECT rr.id, rr.request_status, rr.reason, rd.decision, rd.decided_by_user_account_id, rd.decided_at_utc
FROM replacement_request rr LEFT JOIN replacement_decision rd ON rd.replacement_request_id = rr.id ORDER BY rr.id DESC;

SELECT id, occurred_at_utc, actor_user_account_id, action_code, target_type, target_id, correlation_id
FROM audit_event ORDER BY id DESC LIMIT 50;
```
