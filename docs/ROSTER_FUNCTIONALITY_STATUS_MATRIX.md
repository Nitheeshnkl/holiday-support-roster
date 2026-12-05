# Holiday Support Roster — Functionality Status Matrix

**Verified Against:** Live Spring Boot (`:8080`), ES6+ SPA (`:4174`), MySQL `holiday_roster_dev` (`V1`–`V31`)

---

| Module / Function | Role(s) | Status | Evidence |
|---|---|---|---|
| **Authentication (Login / Logout / Invalid 401)** | All 4 roles | **PASS** | `dev_admin`, `dev_manager`, `dev_tl`, `dev_member` authenticated via `/api/v2/session/login`; invalid credentials rejected with `401`. |
| **Overview Dashboard** | `ADMIN`, `MANAGER`, `TEAM_LEAD`, `MEMBER` | **PASS** | Zero `Access denied` cards for `MEMBER`/`TEAM_LEAD`; role-appropriate duty and management links. |
| **Schedule Calendar & Side Panel** | `ADMIN`, `MANAGER`, `TEAM_LEAD`, `MEMBER` | **PASS** | `PHASE_3_CALENDAR_INSPECTOR`: `rendered: true`, `hasSourceLabel: true`, `hasLiteralNull: false`; `PRIMARY` & `STANDBY` match `My Assignments`. |
| **Roster Period Recurring Weekend Confirmation** | `ADMIN`, `MANAGER` | **PASS** | `PHASE_1_CONFIRM`: Sundays, 2nd & 4th Saturdays resolved with `Source = Recurring rule`, source summary, deduplicated `holiday` creation (`FinalRefinementTests`), zero `null` text. |
| **Assignment Engine Transparency ("Why assigned?")** | `ADMIN`, `MANAGER`, `TEAM_LEAD` | **PASS** | `V31` `assignment_decision_explanation` + `GET /api/v2/assignments/{id}/explanation`; `PHASE_2_WHY_ASSIGNED` modal verified; historical fallback copy verified. |
| **Recurring Holiday Navigation & Edit Actions** | `ADMIN`, `MANAGER` | **PASS** | `PHASE_4_AND_5_HOLIDAYS`: `0` broken `/holidays/recurring-*` links, `227` `Schedule holiday` links, `"Save Changes"` & `"Open Roster Periods"` labels + helper text. |
| **Holiday Creation & Manual Cross-Team Assignment** | `ADMIN`, `MANAGER` | **PASS** | Eligible cross-team assignment succeeds; rotation-ineligible/Admin employees filtered in UI and rejected (`422`) by backend. |
| **Existing Holiday Reconciliation (Dialog & Summary)** | `ADMIN`, `MANAGER` | **PASS** | `PHASE_8_RECONCILE`: explanatory confirmation dialog + `Reconciliation Summary` modal with links created, preserved & generated counts. |
| **Employee Bulk Import & Rotation Eligibility** | `ADMIN` | **PASS** | `PHASE_9_BULK_ELIGIBILITY`: expanded CSV template (`rotation_eligible`, `rotation_start_date`, `team_membership_start_date`), preview eligibility columns, imported employee immediately eligible in `MANUAL` & `AUTO` assignment. |
| **Replacement Request Creation (Present/Future Only)** | `MEMBER`, `MANAGER` | **PASS** | `PHASE_6_REPLACEMENTS` + `FinalRefinementTests`: `FUTURE_PUBLISHED_PRIMARY` filters `>= today`, `PUBLISHED`, no open replacement; backend rejects yesterday (`422`). |
| **Approval Authority Grants (`/authority/grants`)** | `ADMIN` (`ORG.AUTHORITY.MANAGE`) | **PASS** | Admin loads Approval Authority Grants; `MEMBER` blocked. |
| **Availability Declaration** | `MEMBER`, `TEAM_LEAD`, `MANAGER` | **PASS** | UI accurately documents `Pending status` → `APPROVED` lifecycle. |
| **In-App Notifications** | `MEMBER`, `MANAGER` | **PASS** | Outbox-backed in-app notifications render cleanly without spacing defects. |
| **Email Notification Catalog** | Documentation / Audit | **PASS** | Complete implemented inventory documented in `docs/ROSTER_EMAIL_NOTIFICATION_CATALOG.md`. |
| **External SMTP Email Delivery** | System | **BLOCKED (Config)** | Outbox rows written transactionally; SMTP host/credentials unconfigured in `.env` (`EmailDeliveryUnavailableException`). |
| **MySQL Testcontainers Integration Suite** | CI / Local Docker | **PARTIAL / BLOCKED** | `MySqlPersistenceIntegrationTest` skipped `20/20` while Docker Desktop is stopped (unit/Mockito suite `84/84` passed). |
