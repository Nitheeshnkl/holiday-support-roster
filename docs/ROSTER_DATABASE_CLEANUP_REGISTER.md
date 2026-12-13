# Holiday Support Roster — Database Cleanup Register (Stage E)

**Database:** `holiday_roster_dev` (`47` tables, Flyway `V1`–`V31`)  
**Policy:** Zero tables dropped or truncated in Stage E. Explicit user approval required before any schema removal.

---

## Summary Counts
- **REQUIRED:** `30` tables
- **REQUIRED FOR HISTORY/AUDIT:** `5` tables
- **REQUIRED FOR TECHNICAL OPERATION:** `4` tables
- **POTENTIALLY REDUNDANT:** `8` tables (active in code/routes, `0` rows in dev DB)
- **CONFIRMED UNUSED:** `0` tables
- **Total:** `47` tables

---

## Complete 47-Table Inventory

| # | Table Name | Rows | Classification | Entity / Service / Controller / Frontend Usage | FK Dependencies & Migration |
|---|---|---|---|---|---|
| 1 | `employee` | 28 | **REQUIRED** | `Employee`, `OrganizationService`, `OrganizationV2Controller`, `organization-pages.js` | Referenced by `user_account`, `team_membership`, `assignment`, etc. (`V2`) |
| 2 | `team` | 4 | **REQUIRED** | `Team`, `OrganizationService`, `organization-pages.js` | Referenced by `team_membership`, `team_lead_assignment`, `approval_authority_grant` (`V2`) |
| 3 | `team_membership` | 16 | **REQUIRED** | `TeamMembership`, `OrganizationService`, `RosterService` | FK -> `employee`, `team` (`V2`) |
| 4 | `team_lead_assignment` | 4 | **REQUIRED** | `TeamLeadAssignment`, `OrganizationService`, `team-lead-page.js` | FK -> `employee`, `team`, `user_account` (`V2`, `V4`) |
| 5 | `user_account` | 28 | **REQUIRED** | `UserAccount`, `AccountUserDetailsService`, `SessionController` | FK -> `employee` (`V3`) |
| 6 | `app_role` | 3 | **REQUIRED** | `OrganizationService`, `AccountAuthorityRepository` | Referenced by `role_permission`, `user_role_assignment`, `walkthrough` (`V3`, `V16`) |
| 7 | `permission` | 30 | **REQUIRED** | `AccountAuthorityRepository` | Referenced by `role_permission` (`V3`, `V16`, `V22`) |
| 8 | `role_permission` | 66 | **REQUIRED** | `AccountAuthorityRepository` | FK -> `app_role`, `permission` (`V3`, `V26`) |
| 9 | `user_role_assignment` | 28 | **REQUIRED** | `OrganizationService`, `RosterService`, `ReplacementService` | FK -> `user_account`, `app_role` (`V3`) |
| 10 | `organisation_setting` | 0 | **REQUIRED** | `OrganizationSetting`, `OrganizationSettingsService`, `OrganizationBusinessDatePolicy` | Stores org timezone (`V2`, `V23`) |
| 11 | `approval_authority_grant` | 0 | **REQUIRED** | `ApprovalAuthorityGrant`, `ApprovalGrantService`, `/authority/grants` | FK -> `user_account`, `team` (`V12`) |
| 12 | `login_throttle_bucket` | 4 | **REQUIRED** | `LoginThrottleService`, `SessionController` | Rate-limiting buckets (`V25`, `V26`) |
| 13 | `account_action_token` | 0 | **REQUIRED** | `AccountLifecycleService`, `AccountLifecycleController` | FK -> `user_account` (`V3`) |
| 14 | `holiday` | 14 | **REQUIRED** | `Holiday`, `CalendarService`, `HolidayController`, `RosterService`, `holidays-pages.js` | Referenced by `roster_period_holiday`, `roster_slot`, `assignment`, `staffing_gap` (`V8`) |
| 15 | `availability_record` | 0 | **REQUIRED** | `AvailabilityRecord`, `AvailabilityService`, `availability-pages.js` | FK -> `employee`, `user_account` (`V8`, `V30`) |
| 16 | `availability_on_behalf_grant` | 0 | **REQUIRED** | `AvailabilityOnBehalfGrant`, `AvailabilityGrantService` | FK -> `employee`, `user_account` (`V8`, `V23`) |
| 17 | `roster_period` | 3 | **REQUIRED** | `RosterPeriod`, `RosterService`, `RosterController`, `roster-pages.js` | Referenced by `roster_version`, `roster_period_holiday` (`V9`) |
| 18 | `roster_period_holiday` | 14 | **REQUIRED** | `RosterService`, `CalendarService` | FK -> `roster_period`, `holiday` (`V27`) |
| 19 | `roster_version` | 12 | **REQUIRED** | `RosterVersion`, `RosterService`, `ReplacementService` | FK -> `roster_period`, `user_account` (`V9`) |
| 20 | `roster_slot` | 208 | **REQUIRED** | `RosterSlot`, `RosterService`, `Assignment` | FK -> `roster_version`, `holiday` (`V9`) |
| 21 | `roster_holiday_requirement_snapshot` | 78 | **REQUIRED** | `RosterService`, `DutyHistoryService`, `ReplacementService` | FK -> `roster_version`, `holiday` (`V9`, `V19`) |
| 22 | `generation_run` | 13 | **REQUIRED** | `GenerationRun`, `RosterService`, `roster-pages.js` | FK -> `roster_version`, `user_account` (`V9`) |
| 23 | `generation_holiday_input` | 78 | **REQUIRED** | `RosterService.persistGenerationInputs` | FK -> `generation_run`, `holiday` (`V9`) |
| 24 | `generation_candidate_input` | 268 | **REQUIRED** | `RosterService.persistGenerationInputs` | FK -> `generation_run`, `employee` (`V9`) |
| 25 | `assignment` | 208 | **REQUIRED** | `Assignment`, `RosterService`, `ReplacementService`, `DutyHistoryService` | FK -> `roster_slot`, `roster_version`, `holiday`, `employee` (`V9`) |
| 26 | `assignment_decision_explanation` | 171 | **REQUIRED** | `AssignmentExplanation`, `RosterService.getAssignmentExplanation`, `"Why assigned?"` UI | FK -> `assignment` (`V31`) |
| 27 | `staffing_gap` | 0 | **REQUIRED** | `RosterService`, `ReplacementService`, `DutyHistoryService` | FK -> `roster_version`, `holiday` (`V29`) |
| 28 | `replacement_request` | 0 | **REQUIRED** | `ReplacementRequest`, `ReplacementService`, `replacements-pages.js` | FK -> `assignment`, `user_account`, `employee` (`V13`) |
| 29 | `replacement_decision` | 0 | **REQUIRED** | `ReplacementDecision`, `ReplacementService` | FK -> `replacement_request`, `user_account` (`V13`) |
| 30 | `notification_outbox` | 208 | **REQUIRED** | `NotificationOutbox`, `NotificationService`, `NotificationDeliveryWorker`, `notifications-page.js` | FK -> `user_account` (`V1`) |
| 31 | `audit_event` | 87 | **REQUIRED FOR HISTORY/AUDIT** | `AuditEvent`, `AuditQueryService`, `AuditController`, `audit-page.js` | FK -> `user_account` (`V1`, `V4`) |
| 32 | `assignment_change` | 0 | **REQUIRED FOR HISTORY/AUDIT** | `AssignmentChange`, `ReplacementService`, `DutyHistoryService` | FK -> `assignment`, `replacement_request`, `roster_version` (`V13`) |
| 33 | `notification_delivery` | 861 | **REQUIRED FOR HISTORY/AUDIT** | `NotificationDelivery`, `NotificationDeliveryWorker` | FK -> `notification_outbox` (`V1`) |
| 34 | `standby_activation` | 0 | **REQUIRED FOR HISTORY/AUDIT** | `StandbyActivation`, `StandbyActivationService`, `DutyHistoryService` | FK -> `assignment`, `employee`, `user_account` (`V10`) |
| 35 | `standby_vacancy` | 0 | **REQUIRED FOR HISTORY/AUDIT** | `StandbyVacancy`, `StandbyVacancyService`, `standby-page.js` | FK -> `replacement_request`, `roster_version`, `roster_slot`, `holiday`, `assignment`, `employee` (`V24`) |
| 36 | `flyway_schema_history` | 31 | **REQUIRED FOR TECHNICAL OPERATION** | Flyway migration engine | Schema version history |
| 37 | `roster_operation_idempotency` | 13 | **REQUIRED FOR TECHNICAL OPERATION** | `RosterService` idempotent publish/generate | `V9` |
| 38 | `account_invitation_idempotency` | 0 | **REQUIRED FOR TECHNICAL OPERATION** | `AccountLifecycleService.invite` | FK -> `employee` (`V18`) |
| 39 | `roster_revision_request` | 0 | **REQUIRED FOR TECHNICAL OPERATION** | `RosterService.createRevision` idempotency | FK -> `roster_version`, `user_account` (`V15`, `V20`) |
| 40 | `handover_report` | 0 | **POTENTIALLY REDUNDANT** | `HandoverReport`, `HandoverService`, `HandoverController`, `handover-pages.js` (active route, 0 dev rows) | FK -> `assignment`, `user_account` (`V11`) |
| 41 | `handover_item` | 0 | **POTENTIALLY REDUNDANT** | `HandoverItem`, `HandoverService`, `handover-pages.js` (active route, 0 dev rows) | FK -> `handover_report` (`V11`) |
| 42 | `help_category` | 0 | **POTENTIALLY REDUNDANT** | `HelpOnboardingService`, `HelpOnboardingController`, `help-pages.js` (active route, 0 seeded rows) | Referenced by `help_article` (`V14`) |
| 43 | `help_article` | 0 | **POTENTIALLY REDUNDANT** | `HelpOnboardingService`, `help-pages.js` | FK -> `help_category`, `user_account` (`V14`) |
| 44 | `help_article_role` | 0 | **POTENTIALLY REDUNDANT** | `HelpOnboardingService` | FK -> `help_article`, `app_role` (`V14`) |
| 45 | `walkthrough` | 0 | **POTENTIALLY REDUNDANT** | `HelpOnboardingService`, `onboarding-panel.js` | FK -> `app_role` (`V14`) |
| 46 | `walkthrough_step` | 0 | **POTENTIALLY REDUNDANT** | `HelpOnboardingService`, `onboarding-panel.js` | FK -> `walkthrough` (`V14`) |
| 47 | `user_onboarding_progress` | 0 | **POTENTIALLY REDUNDANT** | `HelpOnboardingService`, `onboarding-panel.js` | FK -> `user_account`, `walkthrough` (`V14`) |

---

## Proposed Removal / Retention Decision Gate
- **Zero tables are `CONFIRMED UNUSED`.**
- The `8` `POTENTIALLY REDUNDANT` tables (`handover_*`, `help_*`, `walkthrough*`, `user_onboarding_progress`) back active UI routes (`/handover`, `/help`, onboarding modal) and are **recommended for retention** unless you explicitly decide to retire Shift Handover or In-App Help/Onboarding.
- If retirement of either module is approved in Stage F, a reversible Flyway migration (`V32__retire_...sql`) would only be created after removing its corresponding Java/JS modules.
