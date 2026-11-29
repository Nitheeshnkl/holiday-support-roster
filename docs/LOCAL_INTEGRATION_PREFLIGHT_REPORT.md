# Holiday Support Roster — Local Integration Preflight & Final Verification Report

**Document Version:** 2.0.0 (Post-Execution Verification — Verified Baseline)  
**Verification Date:** 2026-11-29  
**Target Environment:** Local Apple Silicon (macOS), MySQL 9.7.1  
**Project Root:** `/Users/nitheeshvellaiyan/Downloads/Final_Roster`  
**Git Branch:** `main` (working tree preserved; user unstaged changes untouched)  
**Database Name:** `holiday_roster_dev`  
**Runtime Principal:** `'roster_app'@'localhost'`  
**Migration Principal:** `'roster_migrator'@'localhost'`  
**Integration Status:** **FULL GO — Table-Level Grants Executed & 100% Verified**

---

## 1. Executive Summary & Verification Evidence

The approved script `scripts/grant-runtime-least-privilege.sql` (version 1.2.1) was successfully executed against `holiday_roster_dev` using MySQL administrative (`root`) authentication. Post-execution verification was conducted securely with zero password exposure.

### Verified Outcomes:
1. **Total Individual Table Grants:** Exactly **44 tables** verified.
   - **21 Mutable Tables:** Granted `SELECT, INSERT, UPDATE` (zero DELETE, zero DDL).
   - **16 Append-Only Tables:** Granted `SELECT, INSERT` (zero UPDATE, zero DELETE, zero DDL). Verified: `UPDATE audit_event` throws `ERROR 1142: UPDATE command denied to user 'roster_app'@'localhost'`.
   - **7 Read-Only Reference Tables:** Granted `SELECT` only. Verified: `INSERT INTO app_role` throws `ERROR 1142: INSERT command denied to user 'roster_app'@'localhost'`.
2. **Database-Wide Grant Removed:**
   - `GRANT SELECT, INSERT ON holiday_roster_dev.*` was completely removed.
   - Zero database-wide blanket privileges exist for `roster_app`.
3. **Prohibited Privileges Confirmed Denied:**
   - Tested: `DELETE FROM user_account` throws `ERROR 1142: DELETE command denied to user 'roster_app'@'localhost'`.
   - Zero `DROP`, `ALTER`, `CREATE`, `TRUNCATE`, or `GRANT OPTION` privileges exist.
4. **`roster_migrator` Privileges Preserved:**
   - Retains full administrative schema privileges: `GRANT ALL PRIVILEGES ON holiday_roster_dev.* TO 'roster_migrator'@'localhost'`.
5. **Runtime Service Health:**
   - Spring Boot Backend: `http://127.0.0.1:8080/actuator/health` $\to$ `{"groups":["liveness","readiness"],"status":"UP"}`.
   - CSRF Bootstrap: `GET /api/v2/session/csrf` $\to$ `HTTP 200 OK` with `JSESSIONID` and `csrfToken`.
   - Frontend Preview: Active on `http://localhost:4174/` (Real mode) and `http://localhost:4174/?mock=1` (Mock mode).

---

## 2. Actual Verified `SHOW GRANTS` Output

Executed via secure `--defaults-extra-file`:

```sql
SHOW GRANTS FOR 'roster_app'@'localhost';
-- Grants for roster_app@localhost:
GRANT USAGE ON *.* TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`account_action_token` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`account_invitation_idempotency` TO `roster_app`@`localhost`
GRANT SELECT ON `holiday_roster_dev`.`app_role` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`approval_authority_grant` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`assignment_change` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`assignment` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`audit_event` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`availability_on_behalf_grant` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`availability_record` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`employee` TO `roster_app`@`localhost`
GRANT SELECT ON `holiday_roster_dev`.`flyway_schema_history` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`generation_candidate_input` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`generation_holiday_input` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`generation_run` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`handover_item` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`handover_report` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`help_article_role` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`help_article` TO `roster_app`@`localhost`
GRANT SELECT ON `holiday_roster_dev`.`help_category` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`holiday` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`login_throttle_bucket` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`notification_delivery` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`notification_outbox` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`organisation_setting` TO `roster_app`@`localhost`
GRANT SELECT ON `holiday_roster_dev`.`permission` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`replacement_decision` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`replacement_request` TO `roster_app`@`localhost`
GRANT SELECT ON `holiday_roster_dev`.`role_permission` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`roster_holiday_requirement_snapshot` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`roster_operation_idempotency` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`roster_period` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`roster_revision_request` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`roster_slot` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`roster_version` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`standby_activation` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`standby_vacancy` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`team_lead_assignment` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`team_membership` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`team` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`user_account` TO `roster_app`@`localhost`
GRANT SELECT, INSERT, UPDATE ON `holiday_roster_dev`.`user_onboarding_progress` TO `roster_app`@`localhost`
GRANT SELECT, INSERT ON `holiday_roster_dev`.`user_role_assignment` TO `roster_app`@`localhost`
GRANT SELECT ON `holiday_roster_dev`.`walkthrough_step` TO `roster_app`@`localhost`
GRANT SELECT ON `holiday_roster_dev`.`walkthrough` TO `roster_app`@`localhost`
```

---

## 3. Flyway Migration Integrity

- **Database:** `holiday_roster_dev`
- **Total Migrations:** 26 (V1 through V26).
- **Execution Status:** 26 out of 26 succeeded (`success = 1`).
- **Data Loss:** Zero.
- **Backups:** Physical (`~/Desktop/mysql-data-backup-20261129-021535`) and logical (`docs/pre_migration_backup.sql`, 7,733 bytes) verified.

---

## 4. Frontend API Contract Closure

- **Total OpenAPI Operations in `docs/openapi.yaml`:** 76.
- **Implemented Functions in `frontend/js/api/`:** 76.
- **Test Suite Result:** `node --test frontend/tests/frontend.test.mjs` $\to$ **18 passed, 0 failed**.
- **Standby Vacancy Workflow:** Endpoints `/api/v2/standby-vacancies` and `/api/v2/standby-vacancies/{id}/resolve` wired and tested.
