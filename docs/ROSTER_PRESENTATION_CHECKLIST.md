# Holiday Support Roster Management System — Presentation & Live Demo Checklist

This checklist prepares you for a live senior-level architecture & product walkthrough of the Holiday Support Roster Management System running locally.

---

## 1. Pre-Demo Environment Verification (5 Minutes Before)

1. **Database (MySQL 8+ on `127.0.0.1:3306`)**
   - Verify `holiday_roster_dev` is running and Flyway migrations `V1` through `V30` are applied (`success = 1`).
2. **Backend (Spring Boot on `http://127.0.0.1:8080`)**
   - Start with `.env` loaded:
     ```bash
     set -a && source .env && set +a
     export DB_MIGRATION_URL="$DB_URL"
     ./scripts/start-backend-local.sh
     ```
   - Confirm health endpoint returns `{"groups":["liveness","readiness"],"status":"UP"}`:
     ```bash
     curl -s http://127.0.0.1:8080/actuator/health
     ```
3. **Frontend (Zero-Build ES6+ SPA Proxy on `http://localhost:4174`)**
   - Start preview proxy:
     ```bash
     PORT=4174 BACKEND_URL=http://127.0.0.1:8080 node frontend/dev-preview.mjs
     ```
   - Open `http://localhost:4174` in Chrome (ensure real backend mode, NOT `?mock=1`).

---

## 2. Role Accounts & RBAC Matrix to Highlight

| Role | Scope | Key Capabilities | Duty Eligibility |
|---|---|---|---|
| **ADMIN** | `SCOPE:ORG` | Employees, Teams, Accounts, Approval Grants, Holidays, CSV Import, Audit Logs | Excluded from Primary & Standby duty |
| **MANAGER** | `SCOPE:ORG` / `SCOPE:REPLACEMENT:ORGANISATION` | Holidays, CSV Import, Availability/Replacement Approvals, Roster & Team Grid | Eligible if rotation-eligible |
| **TEAM_LEAD** | `SCOPE:TEAM:<teamId>` | Team-scoped visibility, Team Lead views, Scoped approvals when granted | Eligible |
| **MEMBER** | `SCOPE:OWN:<employeeId>` | Personal Schedule, Calendar, Unavailability Requests, Replacement Requests, Notifications | Eligible |

---

## 3. Live Demo Walkthrough Script (Recommended Order)

### Step 1: Login, Security & Role-Based Navigation (3 mins)
1. Open `http://localhost:4174/login` and demonstrate invalid password rejection (`401` + inline alert, no stack trace).
2. Log in as **ADMIN** (`INITIAL_ADMIN_USERNAME` from `.env`).
3. Point out HTTP-only session cookie (`JSESSIONID`), CSRF protection (`X-XSRF-TOKEN`), and role-filtered sidebar navigation.

### Step 2: Organization, Teams & Holiday Calendar (3 mins)
1. Open **Organization / Teams** (`/employees`, `/teams`) to show active teams and rotation-eligible members.
2. Open **Calendar** (`/calendar`) to show monthly holiday classification (`SUNDAY_RECURRING`, `SECOND_SATURDAY_RECURRING`, `FOURTH_SATURDAY_RECURRING`, `PUBLIC`, `COMPANY`) and published roster coverage.

### Step 3: Weekend & Saturday Holiday Creation + Automatic Assignment (4 mins)
1. Navigate to **Create Holiday** (`/holidays/new`).
2. Create a holiday on a **Sunday** or **2nd/4th Saturday** with `Primary count = 1`, `Standby count = 1`, and `Assignment mode = System-generated assignment`.
3. Submit and show that:
   - Sundays, 2nd Saturdays, and 4th Saturdays are **fully eligible** for holiday creation and scheduling.
   - `SchedulingOrchestrator` -> `RosterService` automatically assigns fair Primary & Standby slots and immediately publishes a new `RosterVersion`.

### Step 4: Manual Assignment with Persistent Multi-Team Selection (3 mins)
1. Navigate to **Create Holiday** (`/holidays/new`), choose `Direct/manual assignment`.
2. Check an employee from Team A, then switch the **Filter selected employees by team** dropdown to Team B.
3. Highlight that the **Selected employees** chip bar preserves the Team A selection across filter/search changes.
4. Select a second employee from Team B, save, and verify exact Primary & Standby assignments on `/holidays/:id`.

### Step 5: CSV Bulk Upload & Single Batch Scheduling (3 mins)
1. Navigate to **CSV Bulk Import** (`/holidays/import`).
2. Upload a CSV containing multiple future dates (including a 2nd/4th Saturday).
3. Click **Preview** to show row-level validation (`VALID`, `DUPLICATE`, `INVALID`), then **Commit** to import all valid rows and trigger **one** batch scheduling pass.

### Step 6: Unavailability & Replacement with Immediate Standby Promotion (5 mins)
1. Log in as a **MEMBER** assigned as `PRIMARY` on a future holiday.
2. Show **Submit Unavailability** (`/availability`) and **Request Replacement** (`/replacements`).
3. Log in as **MANAGER** (with active `REPLACEMENT.APPROVE` grant and no recusal conflict).
4. Open the pending replacement request (`/replacements/:id`):
   - Show the **Candidate review** table with the designated **Standby** listed first (`Suggested Standby (First)`).
   - Click **Approve replacement** -> confirm atomic promotion.
5. Open **Roster / Team Grid** (`/roster`) to prove the Standby employee is **immediately `PRIMARY`** on the newly published `RosterVersion` (no stuck `DRAFT`), and log in as the promoted Standby employee to show the in-app notification on `/notifications`.

### Step 7: Audit Trail & Governance (2 mins)
1. Log back in as **ADMIN** and open **Audit Log** (`/audit`) to show immutable `audit_event` records for holiday creation, roster publication, replacement approval, and standby promotion.

---

## 4. Honest Operational Caveats to Mention Upfront

- **Email Delivery (SMTP):** The backend transactionally writes every notification to `notification_outbox` and delivers in-app notifications immediately. External SMTP email delivery requires configuring `EMAIL_HOST`, `EMAIL_PORT`, `EMAIL_USERNAME`, and `EMAIL_PASSWORD` in `.env` (unconfigured in local dev).
- **Test Coverage:** Automated JUnit (`mvn test`) and Node frontend contract tests (`frontend/tests/frontend.test.mjs`) run cleanly; MySQL-specific `@DisabledIfSystemProperty` integration tests require opting into the live DB test property.
