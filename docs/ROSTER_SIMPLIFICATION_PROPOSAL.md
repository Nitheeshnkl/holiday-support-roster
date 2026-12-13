# Holiday Support Roster — Simplification Proposal (Phase 3)

**Rule:** No destructive removal, feature deletion, or table drop is executed without explicit Product Owner approval.

---

## 1. Functionality Proposed for Retirement
- **None automatically.** Zero out-of-scope modules (`Comp-Off`, `Leave`, `Attendance`, `Payroll`, `Ticket management`, `Mutual swaps`) exist in the codebase.

## 2. Backend Code Proposed for Removal
- **None proven unused.** `OrganizationController` (`/api/v1/*`) and `OrganizationService.createLegacyEmployee` are classified as **Legacy Compatibility Code** (retained until external v1 API consumers are confirmed absent).

## 3. Frontend Code Proposed for Removal
- **None.** Every JS page/component/API module and CSS stylesheet is actively imported and tested (`frontend.test.mjs` `26/26`).

## 4. Dependencies Proposed for Removal
- **None.** All `14` Maven dependencies in `pom.xml` are actively required; frontend has zero third-party npm runtime dependencies.

## 5. Database Tables Proposed for Removal
- **Confirmed Unused Tables:** `0`.
- **Optional Feature Tables Requiring Explicit PO Approval Before Any Removal (`8` tables, `0` rows in `holiday_roster_dev`):**
  1. **Shift Handover (`handover_report`, `handover_item`):** Wired to `HandoverController`, `HandoverService`, `handover-pages.js`, and calendar/roster action links.
     - *If retired by PO:* Remove `handover/*`, `handover-pages.js`, `api/handover.js`, routes/links; archive any rows; apply forward-only `V32__retire_handover.sql` (`DROP TABLE IF EXISTS handover_item; DROP TABLE IF EXISTS handover_report;`); rollback via pre-migration `mysqldump`.
  2. **In-App Help & Onboarding (`help_category`, `help_article`, `help_article_role`, `walkthrough`, `walkthrough_step`, `user_onboarding_progress`):** Wired to `HelpOnboardingController`, `HelpOnboardingService`, `help-pages.js`, `onboarding-panel.js`, and `shell.js`.
     - *If retired by PO:* Remove `HelpOnboarding*`, `help-pages.js`, `onboarding-panel.js`, `api/help.js`, `api/onboarding.js`; apply forward-only `V32__retire_help_onboarding.sql` dropping child tables (`user_onboarding_progress`, `walkthrough_step`, `help_article_role`) before parent tables (`walkthrough`, `help_article`, `help_category`); rollback via `mysqldump`.

## 6. API Endpoints Proposed for Retirement (Pending External Compatibility Check)
- Legacy `/api/v1/*` mappings (`OrganizationController` + dual `@RequestMapping` `/api/v1` aliases on v2 controllers), after confirming zero external v1 callers.

## 7. Items That Must Be Retained
- All **CORE** and **SUPPORTING** modules (`account`, `organization`, `calendar`, `roster`, `availability`, `replacement`, `authorization`, `history`, `notification`, `audit`, `shared`).
- All `39` **REQUIRED / HISTORY / TECHNICAL** database tables (`employee`, `team*`, `user_account`, `app_role`, `permission`, `role_permission`, `user_role_assignment`, `holiday`, `availability_*`, `roster_*`, `generation_*`, `assignment*`, `staffing_gap`, `replacement_*`, `standby_*`, `notification_*`, `audit_event`, `flyway_schema_history`, `*_idempotency`).

## 8. Items Requiring Explicit Product Owner Approval
1. Whether to retain or retire **Shift Handover** (`handover_report`, `handover_item`).
2. Whether to retain or retire **In-App Help & Onboarding** (`help_*`, `walkthrough*`, `user_onboarding_progress`).
3. Deprecation window for retiring **legacy `/api/v1/*`** compatibility endpoints.
4. Retention/archival window for **SOP 11** (`notification_delivery` and `login_throttle_bucket`).
