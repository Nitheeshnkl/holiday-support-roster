# Roster — Development Role Test Accounts

This document describes the **local-development-only** test accounts provisioned automatically when running Roster with `SPRING_PROFILES_ACTIVE=local`.

## 1. Development Test Accounts

| Role | Email | Username | Development Password | Primary Scope / Notes |
|---|---|---|---|---|
| **ADMIN** | `admin@roster.local` | `dev_admin` | Set in `.env` as `DEV_TEST_ACCOUNTS_PASSWORD` | `SCOPE:ORG` — Organization admin (excluded from Primary/Standby duty) |
| **MANAGER** | `manager@roster.local` | `dev_manager` | Set in `.env` as `DEV_TEST_ACCOUNTS_PASSWORD` | `SCOPE:ORG`, `SCOPE:REPLACEMENT:ORGANISATION` — Org-wide replacement approval |
| **TEAM_LEAD** | `tl@roster.local` | `dev_tl` | Set in `.env` as `DEV_TEST_ACCOUNTS_PASSWORD` | `SCOPE:TEAM:<teamId>` — Assigned Team Lead for `DEV-CORE` (`Dev Core Team`) |
| **MEMBER** | `member@roster.local` | `dev_member` | Set in `.env` as `DEV_TEST_ACCOUNTS_PASSWORD` | `SCOPE:OWN:<employeeId>` — Regular support member in `DEV-CORE` |

> **Existing Admin Preserved:** Your existing `Mukesh` administrator account is never modified or overwritten.

## 2. How Accounts Are Provisioned

- Implemented in `com.holidayroster.account.bootstrap.DevRoleAccountsRunner` (`@Profile("local")`, `@Order(200)`).
- Enabled via `application-local.yaml`:
  - `app.dev.test-accounts.enabled` (`APP_DEV_TEST_ACCOUNTS_ENABLED`, default `true` in `local` profile only)
  - `app.dev.test-accounts.password` (`DEV_TEST_ACCOUNTS_PASSWORD`; must be configured in `.env`)
- **Idempotent:** On every startup, `DevRoleAccountsRunner` checks for each account by email/username/employee and only creates missing records. Passwords, roles, and existing user accounts are never overwritten on restart.
- **Password Encoding:** Uses the application's `BCryptPasswordEncoder` and activates the accounts in `user_account` with exactly one active primary role in `user_role_assignment`.

## 3. How to Log In as Each Role

1. Start the backend (`./scripts/start-backend-local.sh`) and frontend (`PORT=4174 BACKEND_URL=http://127.0.0.1:8080 node frontend/dev-preview.mjs`).
2. Open `http://localhost:4174/login`.
3. Under **Development test accounts (local dev only)**, click **Fill** next to `ADMIN`, `MANAGER`, `TEAM_LEAD`, or `MEMBER`, then click **Sign in**.
   - Clicking **Fill** only populates the login form; authentication still goes through the real `POST /api/v2/session/login` endpoint with CSRF protection and BCrypt verification.

## 4. How to Verify the Active Role

1. **In the UI:** Check the sidebar navigation items (for example, only `ADMIN` sees `Audit Log` and `Approval Authority`; `MEMBER` does not see `People & Teams` or `Standby`).
2. **Via API (`GET /api/v2/session/me`):** Inspect `user.roles`, `user.scopes`, and `user.permissions` in the response.
3. **In MySQL Workbench (`holiday_roster_dev`):**
   ```sql
   SELECT ua.id, ua.username, ua.email, ua.account_status, r.role_code
   FROM user_account ua
   JOIN user_role_assignment ura ON ura.user_account_id = ua.id
   JOIN app_role r ON r.id = ura.role_id
   WHERE ua.email LIKE '%@roster.local'
   ORDER BY ua.id;
   ```

## 5. Security Restrictions

- **Disabled in Production:** Both `DevRoleAccountsRunner` and `DevAccountsController` (`GET /api/v1|v2/session/dev-accounts`) are annotated with `@Profile("local")` and do not exist as Spring beans in any non-local profile.
- **Database Target Guard:** Provisioning aborts unless `spring.datasource.url` points to `localhost` or `127.0.0.1` and `holiday_roster_dev`.
- **No Frontend Hardcoded Secrets:** The frontend contains no hardcoded development passwords; the login selector appears only when the backend's local-only `/session/dev-accounts` endpoint responds with `enabled: true`.
- **No Auth Bypass:** All logins use standard Spring Security authentication, session cookies, and CSRF validation.
