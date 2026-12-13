# Holiday Support Roster — Modules Explained

---

## 1. Module Dependency Diagram

```mermaid
flowchart TD
    Shared["shared (Security, Authz, ApiError, CSRF)"]
    Account["account (Session, Login, Lifecycle, Help/Onboarding)"] --> Shared
    Org["organization (Employees, Teams, Memberships, Bulk CSV, Org Settings)"] --> Shared
    Org --> Account
    Cal["calendar (Holidays, CSV Import, RecurringHolidayPolicy)"] --> Org
    Cal --> Roster
    Avail["availability (Availability/Unavailability & Approvals)"] --> Org
    Roster["roster (Periods, Engine, Reconciliation, Publication)"] --> Org
    Roster --> Cal
    Roster --> Avail
    Roster --> Notif["notification (Outbox & Email Worker)"]
    Roster --> Audit["audit (AuditEvent Log)"]
    Replace["replacement (Requests, Approvals, Standby Promotion)"] --> Roster
    Replace --> Avail
    Replace --> Authz["authorization (ApprovalAuthorityGrant)"]
    Replace --> Notif
    History["history (DutyHistory Projections)"] --> Roster
    Handover["handover (Shift Handover Reports)"] --> Roster
```

---

## 2. Backend & Frontend Module Classification

| Module | Classification | Purpose & Why Needed | Main Backend Files | Main Frontend Files | Main Tables | Roles |
|---|---|---|---|---|---|---|
| **Account & Session** | **CORE** | Login/logout, password resets, activation, throttling, 12h absolute session | `SessionController`, `AccountLifecycleController`, `AbsoluteSessionFilter`, `LoginThrottleService` | `api/session.js`, `state/session-store.js`, `features/auth/auth-pages.js` | `user_account`, `login_throttle_bucket`, `account_action_token` | All |
| **Organization** | **CORE** | Employees, teams, effective-dated memberships, Team Leads, bulk CSV import | `OrganizationV2Controller`, `OrganizationController`, `OrganizationService`, `OrganizationSettingsController` | `features/organization/organization-pages.js`, `team-lead-page.js`, `api/employees.js` | `employee`, `team`, `team_membership`, `team_lead_assignment`, `organisation_setting`, `app_role`, `user_role_assignment` | `ADMIN`, `MANAGER`, `TEAM_LEAD` |
| **Calendar & Weekends** | **CORE** | Holiday CRUD, CSV bulk upload, office weekend policy (Sun, 2nd & 4th Sat) | `HolidayController`, `CalendarService`, `RecurringHolidayPolicy` | `features/holidays/holidays-pages.js`, `features/calendar/calendar-page.js`, `api/holidays.js` | `holiday` | All (`ADMIN`/`MANAGER` manage) |
| **Roster & Engine** | **CORE** | Roster periods, deterministic assignment, reconciliation, publication, explanations | `RosterController`, `RosterService`, `SchedulingOrchestrator` | `features/roster/roster-pages.js`, `api/roster.js` | `roster_period`, `roster_period_holiday`, `roster_version`, `roster_slot`, `generation_run`, `assignment`, `assignment_decision_explanation`, `staffing_gap` | `ADMIN`, `MANAGER` |
| **Availability** | **CORE** | `AVAILABLE`/`UNAVAILABLE` declarations and approval workflow | `AvailabilityController`, `AvailabilityGrantController`, `AvailabilityService` | `features/availability/availability-pages.js`, `api/availability.js` | `availability_record`, `availability_on_behalf_grant` | All |
| **Replacements & Standby** | **CORE** | Employee replacement requests, manager decision, immediate Standby-to-Primary promotion | `ReplacementController`, `StandbyVacancyController`, `ReplacementService`, `StandbyVacancyService` | `features/replacements/replacements-pages.js`, `features/standby/standby-page.js`, `api/replacements.js` | `replacement_request`, `replacement_decision`, `assignment_change`, `standby_activation`, `standby_vacancy` | `MEMBER`, `TEAM_LEAD`, `MANAGER` |
| **Authorization Grants** | **SUPPORTING** | Scoped `REPLACEMENT.APPROVE` delegation (`ORGANISATION` or `TEAM`) | `ApprovalGrantController`, `ApprovalGrantService` | `features/organization/organization-pages.js` (`/authority/grants`) | `approval_authority_grant` | `ADMIN` |
| **Duty History & Dashboard** | **SUPPORTING** | Role-scoped overview widgets and `My Assignments` / duty history views | `DutyHistoryController`, `DutyHistoryService` | `features/dashboard/dashboard-page.js`, `features/history/history-page.js`, `api/history.js` | Read-only JDBC views | All |
| **Notifications & Email** | **SUPPORTING** | In-app notifications and `@Scheduled` SMTP retry worker | `NotificationController`, `NotificationService`, `NotificationDeliveryWorker`, `EmailDeliveryService` | `features/notifications/notifications-page.js`, `api/notifications.js` | `notification_outbox`, `notification_delivery` | All |
| **Audit Logging** | **SUPPORTING** | Append-only audit log for governance and troubleshooting | `AuditController`, `AuditQueryService`, `AuditEvent` | `features/audit/audit-page.js`, `api/audit.js` | `audit_event` | `ADMIN` |
| **Shift Handover** | **OPTIONAL** | Shift handover reports & checklist items for published assignments | `HandoverController`, `HandoverService`, `HandoverReport`, `HandoverItem` | `features/handover/handover-pages.js`, `api/handover.js` | `handover_report`, `handover_item` | `ADMIN`, `MANAGER`, `TEAM_LEAD`, `MEMBER` |
| **Help & Onboarding** | **OPTIONAL** | Role-based help articles and interactive walkthrough progress | `HelpOnboardingController`, `HelpOnboardingService` | `features/help/help-pages.js`, `features/onboarding/onboarding-panel.js` | `help_category`, `help_article`, `help_article_role`, `walkthrough`, `walkthrough_step`, `user_onboarding_progress` | All |

---

## 3. End-to-End Request Trace Example ("Why assigned?")

1. **User Action:** Manager opens `/roster/12` and clicks **"Why assigned?"** on assignment `#171`.
2. **Frontend (`roster-pages.js`):** Calls `rosterApi.getAssignmentExplanation(171)` (`frontend/js/api/roster.js`), which issues `GET /api/v2/assignments/171/explanation` with session cookie.
3. **Security (`AbsoluteSessionFilter` + `SecurityConfiguration`):** Validates active session and loads `ROLE_MANAGER` + `ROSTER.READ` authorities.
4. **Controller (`RosterController.getAssignmentExplanation`):** Extracts `@PathVariable long assignmentId` and `Authentication`, delegates to `RosterService.getAssignmentExplanation(171, actor)`.
5. **Service (`RosterService`):** Verifies `ROSTER.READ` and `canReadAssignment`, loads `Assignment`, `RosterSlot`, `RosterVersion`, `Holiday`, `Employee`, and `AssignmentExplanation` from `AssignmentExplanationRepository`.
6. **Database (`MySQL`):** Queries `assignment_decision_explanation WHERE assignment_id = 171`.
7. **Response & UI:** Returns `AssignmentExplanationView` JSON; `roster-pages.js` renders the accessible `<dialog>` via `openModal(...)` showing eligibility checks, prior `PRIMARY` credits, selection reasons, and competing candidates.
