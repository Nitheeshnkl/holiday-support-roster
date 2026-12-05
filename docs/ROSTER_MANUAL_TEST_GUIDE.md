# Holiday Support Roster — Manual Test & Verification Guide

---

## 1. Local Startup Instructions

1. **Ensure MySQL (`holiday_roster_dev`) is running on `127.0.0.1:3306`.**
2. **Start Backend (`:8080`):**
   ```bash
   set -a && source .env && set +a
   export DB_MIGRATION_URL="$DB_URL"
   ./scripts/start-backend-local.sh
   ```
   Verify: `curl -i http://127.0.0.1:8080/actuator/health` → `HTTP 200`, `status: UP`.
3. **Start Frontend (`:4174`):**
   ```bash
   PORT=4174 BACKEND_URL=http://127.0.0.1:8080 node frontend/dev-preview.mjs
   ```
   Open: `http://localhost:4174` (do **not** append `?mock=1`).

---

## 2. Local Development Accounts (`DEV_TEST_ACCOUNTS_PASSWORD` in `.env`)

| Role | Username | Email | Password |
|---|---|---|---|
| **ADMIN** | `dev_admin` | `admin@roster.local` | `RosterDemo!2026` |
| **MANAGER** | `dev_manager` | `manager@roster.local` | `RosterDemo!2026` |
| **TEAM_LEAD** | `dev_tl` | `tl@roster.local` | `RosterDemo!2026` |
| **MEMBER** | `dev_member` | `member@roster.local` | `RosterDemo!2026` |

---

## 3. Core Manual Test Sequence

1. **Recurring Weekends in Period Confirmation (`Phase 1`):**
   - Log in as `dev_admin` or `dev_manager` → open `/roster` → enter a non-overlapping date range (e.g. `2028-01-01` to `2028-01-31`).
   - Confirm **"Confirm holidays for this period"** displays configured holidays AND recurring **Sunday**, **Second Saturday**, and **Fourth Saturday** dates with `Source = Recurring rule` vs `Configured holiday`, source counts, and no `null`/`undefined` text.
2. **Assignment Engine Transparency (`Phase 2`):**
   - Open `/roster/:periodId` → click **"Why assigned?"** on any assignment.
   - Newly generated assignments (post-`V31`) display selection reasons, eligibility/availability checks, prior `PRIMARY` credits, recency, and competing candidates; historical assignments display *"Explanation unavailable for this historical assignment"*.
3. **Calendar Side Panel & Recurring Navigation (`Phases 3, 4, 5`):**
   - Open `/calendar` → click both a recurring weekend pill and a configured holiday pill → confirm the side panel renders `Source`, `Status`, and `Duty window` with zero `null` text.
   - Open `/holidays` → confirm recurring stubs link to `/holidays/new?date=...` (**Schedule holiday**); open an existing holiday and confirm **"Save Changes"** and **"Open Roster Periods"** labels + helper text.
4. **Reconciliation Confirmation & Summary (`Phase 8`):**
   - On `/roster`, click **Reconcile Existing Holidays** → confirm the explanatory dialog → verify the **Reconciliation Summary** modal displays examined holidays, links created, preserved assignments, generated assignments, skipped items, and published version.
5. **Replacement Request Date Filter (`Phase 6`):**
   - Log in as `dev_member` → open `/replacements/new` → verify **"Your upcoming PRIMARY duties"** lists only today/future `PUBLISHED` `PRIMARY` duties without open requests.
6. **Employee Bulk Import & Eligibility (`Phase 9`):**
   - Log in as `dev_admin` → open `/employees` → **Bulk import CSV** → download template, upload CSV with `rotation_eligible=true` → click **Preview CSV** → confirm `Rotation eligible = Yes` and `Manual / Auto eligible = Manual & Auto` → **Confirm & import** → verify the imported employee appears in `/holidays/new` under `MANUAL` assignment mode.
