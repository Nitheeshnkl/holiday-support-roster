# Roster — Phase 1 Database Simplification & Obsolete Table Audit

**Audit Mode:** Strictly Read-Only (`SELECT` queries against `holiday_roster_dev` and `information_schema`, plus static code inspection of `src/main/java/`, `src/main/resources/db/migration/`, and `frontend/js/`).  
**Database Inspected:** MySQL 9.7.1 (`holiday_roster_dev`)  
**Total Tables Found:** **45 tables** (44 application tables + `flyway_schema_history`)  
**Scope:** Phase 1 Audit & Proposed Simplification Plan only. No schema, data, migrations, or application source files were modified.

---

## 1. Executive Summary

Although the prompt references ~22 core tables, live inspection of `holiday_roster_dev` shows **45 physical tables** (44 application tables + `flyway_schema_history`). Under the simplified Roster workflow (bulk CSV holiday upload -> automatic generation -> automatic publication -> email notifications, availability approval, direct replacement, and removal of manual roster periods/revisions/standby activation/replacement requests):

- **28 tables** are **ESSENTIAL** (core organization, auth, holidays, availability, generation, publication, work history, notifications, audit, member handover, and Flyway metadata).
- **4 tables** are **HISTORICAL** (`assignment_change`, `replacement_request`, `replacement_decision`, `standby_vacancy`) and **must be retained or archived** to preserve Work History, reassignment trails, and existing foreign keys.
- **10 tables** are **REDUNDANT / REVIEW REQUIRED** (`roster_period`, `roster_period_holiday`, `approval_authority_grant`, `availability_on_behalf_grant`, plus 6 Help/Onboarding tables) — they either still hold active foreign-key constraints from `roster_version` / `replacement_decision` or are explicitly requested to remain dormant (`approval_authority_grant`).
- **2 tables** are **REMOVAL CANDIDATES** (`standby_activation` [0 rows] and `roster_revision_request` [1 row]) once their backend/frontend code references are removed in Phase 2.

**Estimated Final Table Count (clearly labeled as an estimate):**
- **Conservative Phase 2 (drop confirmed obsolete tables only):** **43 tables** (42 application tables + `flyway_schema_history`), removing `standby_activation` and `roster_revision_request`.
- **Extended Phase 2 (after refactoring `roster_period` / `roster_period_holiday` and deciding on Help/Onboarding):** **35–41 tables** (requires refactoring `roster_version.roster_period_id` FK and archiving/migrating historical rows first).

---

## 2. Complete 45-Table Inventory & Dependency Map

*(Exact row counts verified via `SELECT COUNT(*)` on `holiday_roster_dev`.)*

### Group 1: Organization, Accounts, Roles & Security (13 Tables)

| Table Name | Rows | PK | Key Foreign Keys | Key Indexes / Unique Constraints | Code References (Java & Frontend) | Classification | Decision |
|---|---|---|---|---|---|---|---|
| `employee` | 85 | `id` | None | `uq_employee_code`, `uq_employee_work_email` | `Employee.java`, `EmployeeRepository`, `OrganizationService`, `RosterService`, `DutyHistoryService`, `organization-pages.js` | **ESSENTIAL** | **Retain** |
| `user_account` | 85 | `id` | `employee_id -> employee.id` | `uq_user_account_employee`, `uq_user_account_username`, `uq_user_account_email` | `UserAccount.java`, `UserAccountRepository`, `SessionController`, `AccountUserDetailsService`, `auth-pages.js` | **ESSENTIAL** | **Retain** |
| `app_role` | 4 | `id` | None | `uq_app_role_code` (`ADMIN`, `MANAGER`, `TEAM_LEAD`, `MEMBER`) | `AccountAuthorityRepository`, `OrganizationService`, `DevRoleAccountsRunner`, `organization-pages.js` | **ESSENTIAL** | **Retain** |
| `permission` | 30 | `id` | None | `uq_permission_code` | `AccountAuthorityRepository`, `OrganizationService` | **ESSENTIAL** | **Retain** |
| `role_permission` | 66 | `role_id, permission_id` | `role_id -> app_role.id`, `permission_id -> permission.id` | PK composite | `AccountAuthorityRepository` | **ESSENTIAL** | **Retain** |
| `user_role_assignment` | 106 | `id` | `user_account_id`, `assigned_by_user_account_id -> user_account.id`, `role_id -> app_role.id` | `ix_user_role_effective` | `AccountAuthorityRepository`, `OrganizationService`, `RosterService` (Admin exclusion), `ReplacementService` | **ESSENTIAL** | **Retain** |
| `team` | 27 | `id` | None | `uq_team_code` | `Team.java`, `TeamRepository`, `OrganizationService`, `organization-pages.js` | **ESSENTIAL** | **Retain** |
| `team_membership` | 75 | `id` | `employee_id -> employee.id`, `team_id -> team.id` | `ix_team_membership_employee_interval`, `ix_team_membership_team_interval` | `TeamMembership.java`, `RosterService`, `DutyHistoryService`, `organization-pages.js` (Team allocation) | **ESSENTIAL** | **Retain** |
| `team_lead_assignment` | 21 | `id` | `team_id -> team.id`, `employee_id -> employee.id`, `assigned_by_user_account_id -> user_account.id` | `ix_team_lead_team_interval` | `TeamLeadAssignment.java`, `AccountAuthorityRepository`, `OrganizationService`, `team-lead-page.js` | **ESSENTIAL** | **Retain** |
| `organisation_setting` | 0 | `id` | None | `setting_key` | `OrganizationSetting.java`, `OrganizationSettingsService`, `OrganizationBusinessDatePolicy`, `DutyHistoryService` | **ESSENTIAL** | **Retain** |
| `account_action_token` | 26 | `id` | `user_account_id -> user_account.id` | `uq_account_action_token_hash`, `ix_account_action_token_account_purpose_expiry` | `AccountLifecycleService` (invites, activation, password reset), `SessionController`, `auth-pages.js` | **ESSENTIAL** | **Retain** |
| `account_invitation_idempotency` | 26 | `idempotency_key` | `employee_id -> employee.id` | `ix_invitation_idempotency_employee` | `AccountLifecycleService`, `AccountLifecycleController`, `organization-pages.js` | **ESSENTIAL** | **Retain** |
| `login_throttle_bucket` | 27 | `id` | None | bucket key hash | `LoginThrottleService` (login & password-reset rate limiting) | **ESSENTIAL** | **Retain** |

### Group 2: Holidays & Availability (3 Tables)

| Table Name | Rows | PK | Key Foreign Keys | Key Indexes / Unique Constraints | Code References (Java & Frontend) | Classification | Decision |
|---|---|---|---|---|---|---|---|
| `holiday` | 15 | `id` | None | `uq_holiday_date`, `ix_holiday_date_status` | `Holiday.java`, `HolidayRepository`, `CalendarService`, `RosterService`, `DutyHistoryService`, `holidays-pages.js`, `calendar-page.js` | **ESSENTIAL** | **Retain** |
| `availability_record` | 33 | `id` | `employee_id -> employee.id`, `recorded_by_user_account_id -> user_account.id`, `supersedes_availability_record_id -> availability_record.id` | `ix_availability_employee_interval`, `ix_availability_interval` | `AvailabilityRecord.java`, `AvailabilityRepository`, `AvailabilityService`, `RosterService`, `availability-pages.js` | **ESSENTIAL** | **Retain** *(Needs approval status column in Phase 2 for Section 4.1)* |
| `availability_on_behalf_grant` | 24 | `id` | `employee_id -> employee.id`, `grantee_user_account_id`, `granted_by_user_account_id -> user_account.id` | validity indexes | `AvailabilityOnBehalfGrant.java`, `AvailabilityGrantService`, `AvailabilityService`, `availability-pages.js` | **REDUNDANT** | **Review** *(Delegation can use role scopes `ADMIN`/`TEAM_LEAD`; 24 existing rows)* |

### Group 3: Roster Lifecycle, Generation & Assignments (11 Tables)

| Table Name | Rows | PK | Key Foreign Keys | Key Indexes / Unique Constraints | Code References (Java & Frontend) | Classification | Decision |
|---|---|---|---|---|---|---|---|
| `roster_version` | 17 | `id` | `roster_period_id -> roster_period.id`, `parent_version_id -> roster_version.id`, `created_by_user_account_id`, `published_by_user_account_id -> user_account.id` | `uq_roster_version_number`, `ix_roster_version_period_status` | `RosterVersion.java`, `RosterService`, `AssignmentRepository`, `DutyHistoryService`, `roster-pages.js` | **ESSENTIAL** | **Retain** *(Stores published roster versions & history)* |
| `roster_slot` | 36 | `id` | `(roster_version_id, holiday_id) -> roster_holiday_requirement_snapshot` | `uq_roster_slot`, `ix_roster_slot_version_holiday` | `RosterSlot.java`, `RosterService`, `AssignmentRepository`, `DutyHistoryService` | **ESSENTIAL** | **Retain** |
| `assignment` | 34 | `id` | `roster_slot_id`, `roster_version_id`, `holiday_id`, `employee_id`, `assigned_by_user_account_id`, `generation_run_id`, `source_assignment_id` | `uq_assignment_slot_employee`, `uq_assignment_version_holiday_employee`, `ix_assignment_employee_status_holiday` | `Assignment.java`, `AssignmentRepository`, `RosterService`, `DutyHistoryService`, `calendar-page.js` | **ESSENTIAL** | **Retain** |
| `generation_run` | 11 | `id` | `roster_version_id -> roster_version.id`, `created_by_user_account_id -> user_account.id` | `uq_generation_run_number`, `uq_generation_run_idempotency` | `GenerationRun.java`, `RosterService`, `roster-pages.js` | **ESSENTIAL** | **Retain** *(Section 2.5 requires traceable unique roster codes per run)* |
| `generation_holiday_input` | 11 | `id` | `generation_run_id -> generation_run.id`, `holiday_id -> holiday.id` | `uq_generation_holiday`, `uq_generation_holiday_order` | `RosterService` (native SQL snapshot of holidays per run) | **ESSENTIAL** | **Retain** *(Section 1.3 requires consistent snapshot per run)* |
| `generation_candidate_input` | 719 | `id` | `generation_run_id -> generation_run.id`, `employee_id -> employee.id`, `team_id_snapshot -> team.id` | `uq_generation_candidate` | `RosterService` (fairness/eligibility snapshot per run) | **ESSENTIAL** | **Retain** |
| `roster_holiday_requirement_snapshot` | 17 | `id` | `roster_version_id -> roster_version.id`, `holiday_id -> holiday.id` | `uq_roster_holiday_requirement` | `RosterSlot` FK parent, `AssignmentRepository.lastEffectivePrimaryDates()`, `DutyHistoryService`, `RosterService` | **ESSENTIAL** | **Retain** |
| `roster_operation_idempotency` | 10 | `idempotency_key` | None | PK | `RosterService` (prevents duplicate generation/publish) | **ESSENTIAL** | **Retain** |
| `roster_period` | 12 | `id` | None | `uq_roster_period_code`, `ix_roster_period_status_dates` | `RosterPeriod.java`, `RosterService`, `ReplacementService`, `roster-pages.js` | **REDUNDANT** | **Retain for now / Refactor in Phase 2** *(Blocked by `roster_version.roster_period_id` NOT NULL FK)* |
| `roster_period_holiday` | 11 | `id` | `roster_period_id -> roster_period.id`, `holiday_id -> holiday.id` | `uq_roster_period_holiday`, `ix_rph_holiday` | `RosterService` (explicit period-holiday join added in V27) | **REDUNDANT** | **Review / Remove only if `roster_period` is retired** |
| `roster_revision_request` | 1 | `id` | `source_version_id -> roster_version.id`, `child_version_id -> roster_version.id`, `requested_by_user_account_id -> user_account.id` | PK | `RosterService.createRevision` (native SQL; no JPA entity) | **REMOVAL CANDIDATE** | **Remove in Phase 2** *(Sections 1.2 & 6.6 remove manual revisions)* |

### Group 4: Replacements, Standby & Authority Grants (6 Tables)

| Table Name | Rows | PK | Key Foreign Keys | Key Indexes / Unique Constraints | Code References (Java & Frontend) | Classification | Decision |
|---|---|---|---|---|---|---|---|
| `assignment_change` | 10 | `id` | `effective_roster_version_id`, `prior_assignment_id`, `new_assignment_id`, `replacement_request_id`, `changed_by_user_account_id` | `fk_assignment_change_*` | `AssignmentChange.java`, `ReplacementService`, `DutyHistoryService` (`REPLACED_ASSIGNMENT` + reassignment history) | **HISTORICAL** *(also Essential for Section 6.3/12)* | **Retain** |
| `replacement_request` | 5 | `id` | `original_assignment_id`, `requested_for_employee_id`, `requester_user_account_id`, `selected_replacement_employee_id`, `suggested_standby_assignment_id` | status indexes | `ReplacementRequest.java`, `ReplacementService`, `assignment_change` FK, `standby_vacancy` FK | **HISTORICAL** | **Retain** *(Section 6.7: preserve existing replacement history)* |
| `replacement_decision` | 5 | `id` | `replacement_request_id`, `approver_user_account_id`, `selected_replacement_employee_id`, `authority_grant_id`, `roster_version_id_at_decision` | FK indexes | `ReplacementDecision.java`, `ReplacementService` | **HISTORICAL** | **Retain** *(Preserves historical approval decisions)* |
| `approval_authority_grant` | 10 | `id` | `user_account_id`, `granted_by_user_account_id`, `revoked_by_user_account_id`, `team_id` | `ix_approval_grant_account_validity` | `ApprovalAuthorityGrant.java`, `ApprovalGrantService`, `AccountAuthorityRepository`, `replacement_decision` FK | **REDUNDANT** | **Retain dormant** *(Section 4.3: keep underlying code/table for future use)* |
| `standby_vacancy` | 5 | `id` | `replacement_request_id`, `roster_version_id`, `roster_slot_id`, `holiday_id`, `source_standby_assignment_id`, `promoted_employee_id`, `selected_employee_id`, `resolved_by_user_account_id` | status indexes | `StandbyVacancy.java`, `StandbyVacancyService`, `ReplacementService`, `RosterService` | **HISTORICAL** | **Retain / Archive** *(5 historical rows linked to `replacement_request`)* |
| `standby_activation` | 0 | `id` | `standby_assignment_id`, `primary_assignment_id`, `activated_for_employee_id`, `activated_by_user_account_id` | unique on `primary_assignment_id` | `StandbyActivation.java`, `StandbyActivationService`, `StandbyActivationController`, `DutyHistoryService`, `standby-page.js` | **REMOVAL CANDIDATE** | **Remove in Phase 2** *(Section 8.6 removes Standby Activation; 0 rows)* |

### Group 5: Handover, Audit, Notifications, Help & Flyway (12 Tables)

| Table Name | Rows | PK | Key Foreign Keys | Key Indexes / Unique Constraints | Code References (Java & Frontend) | Classification | Decision |
|---|---|---|---|---|---|---|---|
| `handover_report` | 0 | `id` | `assignment_id -> assignment.id`, `author_user_account_id -> user_account.id`, `supersedes_handover_report_id -> handover_report.id` | FK indexes | `HandoverReport.java`, `HandoverService`, `HandoverController`, `handover-pages.js` | **ESSENTIAL** | **Retain** *(Section 5.4/6.4: Member handover retained; Manager/Admin UI removed)* |
| `handover_item` | 0 | `id` | `handover_report_id -> handover_report.id` | FK index | `HandoverItem.java`, `HandoverService` | **ESSENTIAL** | **Retain** |
| `audit_event` | 402 | `id` | `actor_user_account_id -> user_account.id` | `ix_audit_event_occurred_at`, `ix_audit_event_correlation` | `AuditEvent.java`, `AuditEventRepository`, `AuditQueryService`, all services, `audit-page.js` | **ESSENTIAL** | **Retain** |
| `notification_outbox` | 80 | `id` | `recipient_user_account_id -> user_account.id` | `ix_notification_outbox_status_next` | `NotificationOutbox.java`, `NotificationDeliveryWorker` (`@Scheduled`), `NotificationService`, `notifications-page.js` | **ESSENTIAL** | **Retain** |
| `notification_delivery` | 475 | `id` | `notification_outbox_id -> notification_outbox.id` | FK index | `NotificationDelivery.java`, `NotificationDeliveryWorker` (`@Scheduled`) | **ESSENTIAL** | **Retain** |
| `help_category` | 1 | `id` | None | category code | `HelpOnboardingService`, `HelpOnboardingController`, `help-pages.js` | **REDUNDANT** | **Review / Retain** |
| `help_article` | 0 | `id` | `help_category_id`, `authored_by_user_account_id` | FK indexes | `HelpOnboardingService`, `help-pages.js` | **REDUNDANT** | **Review / Retain** |
| `help_article_role` | 0 | `help_article_id, role_id` | `help_article_id`, `role_id` | PK composite | `HelpOnboardingService` | **REDUNDANT** | **Review / Retain** |
| `walkthrough` | 0 | `id` | `role_id -> app_role.id` | `uq_walkthrough_code` | `HelpOnboardingService`, `SessionController`, `onboarding-panel.js` | **REDUNDANT** | **Review / Retain** |
| `walkthrough_step` | 0 | `id` | `walkthrough_id -> walkthrough.id` | `uq_walkthrough_step` | `HelpOnboardingService` | **REDUNDANT** | **Review / Retain** |
| `user_onboarding_progress` | 0 | `id` | `user_account_id`, `walkthrough_id` | `uq_user_walkthrough_version` | `HelpOnboardingService` | **REDUNDANT** | **Review / Retain** |
| `flyway_schema_history` | 27 | `installed_rank` | None | `flyway_schema_history_s_idx` | Flyway migration engine | **ESSENTIAL** | **Retain** |

---

## 3. Specific Investigation of Obsolete Workflow Table Groups (Section 18.3)

| Target Group | Tables | Safe to Remove Now? | Reason & Dependencies |
|---|---|---|---|
| **Roster period & period-holiday** | `roster_period` (12), `roster_period_holiday` (11) | **Not without refactoring** | `roster_version.roster_period_id` is `NOT NULL` with `fk_roster_version_period`. Dropping `roster_period` requires migrating `roster_version` to an auto-generated/system period or removing `roster_period_id` first. |
| **Draft & Revision tables** | `roster_revision_request` (1) | **Yes (after code cleanup)** | `roster_revision_request` has 1 row and is only used by `RosterService.createRevision`. `roster_version` itself is **ESSENTIAL** for published history and cannot be removed. |
| **Replacement requests & decisions** | `replacement_request` (5), `replacement_decision` (5) | **No — Retain as Historical** | Section 6.7 requires preserving existing replacement history, and `assignment_change.replacement_request_id` references `replacement_request.id`. |
| **Standby & Activation** | `standby_activation` (0), `standby_vacancy` (5) | **`standby_activation`: Yes** / **`standby_vacancy`: Retain or Archive** | `standby_activation` has 0 rows and is obsolete per Section 8.6. `standby_vacancy` has 5 historical rows tied to `replacement_request` and `roster_slot`. |
| **Handover / Shift Notes** | `handover_report` (0), `handover_item` (0) | **No — Retain** | Section 5.4 & 6.4 retain employee-facing handover reporting while removing Manager/Admin handover controls. |
| **Approval Authority** | `approval_authority_grant` (10) | **No — Retain dormant** | Section 4.3 explicitly keeps underlying Approval Authority code/data for future use, and `replacement_decision` references it. |

---

## 4. Proposed Phase 2 Removal Order & Flyway Migration Plan (For Future Approval)

**Preconditions before Phase 2 execution:**
1. Confirm target environment (`holiday_roster_dev`, never production without full backup).
2. Take a full `mysqldump` backup (schema + data) of `holiday_roster_dev`.
3. Remove Java/frontend code references first so no orphaned entities, repositories, or queries remain:
   - Remove `StandbyActivation`, `StandbyActivationRepository`, `StandbyActivationService`, `StandbyActivationController`, `DutyHistoryService` `STANDBY_ACTIVATION` branch, and `standby-page.js` activation references.
   - Remove `RosterService.createRevision` and `roster_revision_request` native SQL references.
4. Create Flyway migration **`V28__remove_obsolete_standby_activation_and_revision_tables.sql`**:
   - Step 1: Drop foreign keys on `standby_activation` (`fk_standby_activation_actor`, `fk_standby_activation_employee`, `fk_standby_activation_primary`, `fk_standby_activation_standby`), then `DROP TABLE standby_activation;`.
   - Step 2: Archive/verify the 1 row in `roster_revision_request` is already captured in `audit_event`, drop foreign keys (`fk_roster_revision_child`, `fk_roster_revision_requester`, `fk_roster_revision_source`), then `DROP TABLE roster_revision_request;`.
   - Step 3: Clean up obsolete `STANDBY.ACTIVATE` / `ROSTER.REVISE` permission mappings from `role_permission` and `permission` if no longer used by any endpoint.

---

## 5. Risks & Backup / Recovery Strategy

- **Risk 1 (Broken Foreign Keys):** `roster_version`, `assignment_change`, `replacement_decision`, and `standby_vacancy` have strict `ON DELETE RESTRICT` foreign keys. Never use `SET FOREIGN_KEY_CHECKS=0`.
- **Risk 2 (Work History Breakage):** `DutyHistoryService` joins `assignment`, `roster_slot`, `roster_version`, `holiday`, `roster_holiday_requirement_snapshot`, `employee`, `assignment_change`, and `team_membership`. Dropping any of these breaks Work History.
- **Risk 3 (Rollback):** Before executing Phase 2 `V28`, capture `mysqldump --single-transaction --routines --triggers holiday_roster_dev > docs/pre_v28_backup.sql` so full schema and data can be restored cleanly if needed.
