# Holiday Support Roster — Database Schema Guide

**Engine:** MySQL (`holiday_roster_dev`)  
**Migration Tool:** Flyway (`src/main/resources/db/migration/V1__*.sql` through `V31__*.sql`)  
**Hibernate Mode:** `ddl-auto: validate` (schema changes must go through Flyway migrations; runtime DB user `DB_APP_USERNAME` should hold DML only, never DDL).

---

## 1. Domain Table Groups (`47` Tables Total)

### A. Organization, Accounts & RBAC (`14` tables)
- `employee`: Core staff profile, `status` (`ACTIVE`/`INACTIVE`), `employment_start_date`, `employment_end_date`, `rotation_eligible_from`, `rotation_eligible_to`.
- `team`, `team_membership`, `team_lead_assignment`: Team definitions and non-overlapping effective-dated memberships and Team Lead appointments.
- `user_account`, `app_role`, `permission`, `role_permission`, `user_role_assignment`: Authentication credentials (BCrypt), roles (`ADMIN`, `MANAGER`, `TEAM_LEAD`, `MEMBER`), and effective-dated role grants.
- `approval_authority_grant`: Scoped replacement-approval grants (`ORGANISATION` or `TEAM`).
- `organisation_setting`: Organization timezone (`timezone_id`).
- `login_throttle_bucket`, `account_action_token`, `account_invitation_idempotency`: Security rate limiting and account activation/password reset tokens.

### B. Calendar & Availability (`3` tables)
- `holiday`: Active/inactive/cancelled holiday dates (`holiday_date` unique), `primary_count`, `standby_count`, `category`, `duty_window_start_utc`, `duty_window_end_utc`.
- `availability_record`, `availability_on_behalf_grant`: Employee `AVAILABLE`/`UNAVAILABLE` declarations (`PENDING` → `APPROVED`/`REJECTED`/`WITHDRAWN`).

### C. Roster Lifecycle & Engine (`11` tables)
- `roster_period`: Non-overlapping planning windows (`period_code` unique, `start_date`, `end_date`, `period_status`).
- `roster_period_holiday`: Join table linking `roster_period` and `holiday` (`uq_roster_period_holiday`).
- `roster_version`: Versioned snapshots per period (`DRAFT`, `REVIEWED`, `PUBLISHED`, `SUPERSEDED`, `CANCELLED`).
- `roster_holiday_requirement_snapshot`, `roster_slot`: Immutable snapshot of holiday staffing counts and `PRIMARY`/`STANDBY` slot definitions per version.
- `generation_run`, `generation_holiday_input`, `generation_candidate_input`: Deterministic engine run metadata, input fingerprints, and candidate inputs.
- `assignment`: Employee-to-slot assignments (`AUTO`, `MANUAL`, `REPLACEMENT`) with status (`PROPOSED`, `PUBLISHED`, `CURRENT`, `REPLACED`, `CANCELLED`).
- `assignment_decision_explanation` (`V31`): Per-assignment eligibility, fairness credit, and competing-candidate explanation JSON.
- `roster_operation_idempotency`: Idempotency keys for generation/publication operations.

### D. Staffing Gaps, Replacements & Handover (`10` tables)
- `staffing_gap`: Unfilled Primary/Standby slot diagnostics.
- `roster_revision_request`: Revision idempotency and request fingerprints.
- `replacement_request`, `replacement_decision`, `assignment_change`, `standby_activation`, `standby_vacancy`: Replacement requests, manager decisions, Standby-to-Primary promotion lineage, and Standby vacancy backfill.
- `handover_report`, `handover_item`: Shift handover notes linked to assignments.

### E. Notifications, Audit, Help & Technical (`9` tables)
- `notification_outbox`, `notification_delivery`: Transactional outbox and append-only SMTP delivery attempt log.
- `audit_event`: Append-only business and security audit trail.
- `help_category`, `help_article`, `help_article_role`, `walkthrough`, `walkthrough_step`, `user_onboarding_progress`: In-app help articles and role walkthroughs.
- `flyway_schema_history`: Flyway migration ledger (`V1`–`V31`).

---

## 2. Retention & Backup Rules

- **Never delete/truncate:** `roster_period`, `roster_version`, `assignment`, `assignment_change`, `replacement_request`, `replacement_decision`, `audit_event`, `flyway_schema_history`.
- **Operational archival candidates (requires IT approval):** `notification_delivery` (`> 180` days) and expired `login_throttle_bucket` (`> 30` days).
