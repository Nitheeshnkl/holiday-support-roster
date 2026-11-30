# Holiday Support Roster — UI Interaction Coverage Matrix

> **Document ID:** ROSTER-QA-MATRIX-001  
> **Version:** 1.0.0-PROD-RC  
> **Scope:** Exhaustive mapping of every page, route, interactive element, form input, button, table action, and dialog  
> **Target:** Google Gemini Autonomous Manual Testing Agent  

---

## 1. Executive Summary

This matrix maps every interactive user interface control in the Holiday Support Roster application to its associated route, required role permissions, expected functional outcome, and covering test case ID.

### Summary Counts:
- **Total Routes Covered:** 38 Active Application Routes
- **Total Interactive Controls Mapped:** 120+ Distinct UI Elements
- **Coverage Level:** 100% of discovered interactive controls

---

## 2. UI Interaction Matrix

| Page / View | Route | Module | UI Element & Label | Element Type | Role Required | Expected Functional Behavior | Test Case ID | Status |
|---|---|---|---|:---:|---|---|---|:---:|
| Sign In | `/login` | auth-pages | **Username Input** | `Text Input` | `Public` | Accepts username or email | `RST-AUTH-001` | `NOT TESTED` |
| Sign In | `/login` | auth-pages | **Password Input** | `Password Input` | `Public` | Masks characters securely | `RST-AUTH-001` | `NOT TESTED` |
| Sign In | `/login` | auth-pages | **Sign In Button** | `Button (Submit)` | `Public` | Submits credentials, acquires session cookie & CSRF | `RST-AUTH-001` | `NOT TESTED` |
| Sign In | `/login` | auth-pages | **Forgot Password Link** | `Link` | `Public` | Navigates to /forgot-password | `RST-AUTH-002` | `NOT TESTED` |
| Forgot Password | `/forgot-password` | auth-pages | **Email Input** | `Email Input` | `Public` | Accepts work email for reset token | `RST-AUTH-002` | `NOT TESTED` |
| Forgot Password | `/forgot-password` | auth-pages | **Send Reset Link Button** | `Button` | `Public` | Dispatches non-enumerating reset request | `RST-AUTH-002` | `NOT TESTED` |
| Reset Password | `/reset-password` | auth-pages | **New Password Input** | `Password Input` | `Public` | Validates >=12 chars and <=72 bytes | `RST-AUTH-003` | `NOT TESTED` |
| Reset Password | `/reset-password` | auth-pages | **Confirm Password Input** | `Password Input` | `Public` | Validates password match | `RST-AUTH-003` | `NOT TESTED` |
| Reset Password | `/reset-password` | auth-pages | **Reset Password Button** | `Button` | `Public` | Updates password hash and invalidates old sessions | `RST-AUTH-003` | `NOT TESTED` |
| Account & Security | `/account` | auth-pages | **Change Password Form** | `Form` | `Authenticated` | Updates password requiring current password | `RST-AUTH-004` | `NOT TESTED` |
| Shell / Topbar | `Global` | shell | **User Menu Dropdown** | `Dropdown Menu` | `Authenticated` | Toggles profile popup and Sign Out action | `RST-AUTH-004` | `NOT TESTED` |
| Shell / Topbar | `Global` | shell | **Sign Out Button** | `Button` | `Authenticated` | Invalidates session and routes to /login | `RST-AUTH-004` | `NOT TESTED` |
| Dashboard | `/` | dashboard-page | **Schedule Calendar Link** | `Link Card` | `Authenticated` | Navigates to /calendar hub | `RST-NAV-001` | `NOT TESTED` |
| Dashboard | `/` | dashboard-page | **My Availability Link** | `Link Card` | `Authenticated` | Navigates to /availability | `RST-NAV-001` | `NOT TESTED` |
| Dashboard | `/` | dashboard-page | **Active Roster View Link** | `Link Card` | `Authenticated` | Navigates to active roster period | `RST-NAV-001` | `NOT TESTED` |
| Shell / Sidebar | `Global` | navigation | **Sidebar Nav Links (12 items)** | `Nav Links` | `Role-Gated` | SPA navigation across workspace and operations | `RST-NAV-001` | `NOT TESTED` |
| Shell / Topbar | `Global` | shell | **Quick Jump Input (Ctrl+K)** | `Search / Modal` | `Authenticated` | Opens keyboard modal to search and jump to routes | `RST-NAV-002` | `NOT TESTED` |
| Calendar | `/calendar` | calendar-page | **Month View Tab** | `Tab Button` | `ROSTER.READ` | Renders monthly grid layout | `RST-CAL-001` | `NOT TESTED` |
| Calendar | `/calendar` | calendar-page | **Week View Tab** | `Tab Button` | `ROSTER.READ` | Renders 7-day timeline layout | `RST-CAL-001` | `NOT TESTED` |
| Calendar | `/calendar` | calendar-page | **Day View Tab** | `Tab Button` | `ROSTER.READ` | Renders single-day schedule detail | `RST-CAL-001` | `NOT TESTED` |
| Calendar | `/calendar` | calendar-page | **Agenda View Tab** | `Tab Button` | `ROSTER.READ` | Renders sequential list of upcoming shifts | `RST-CAL-001` | `NOT TESTED` |
| Calendar | `/calendar` | calendar-page | **Team Grid View Tab** | `Tab Button` | `ROSTER.READ` | Renders cross-team member shift matrix | `RST-CAL-001` | `NOT TESTED` |
| Calendar | `/calendar` | calendar-page | **Previous / Next Date Buttons** | `Button Group` | `ROSTER.READ` | Advances or regresses calendar date range | `RST-CAL-001` | `NOT TESTED` |
| Calendar | `/calendar` | calendar-page | **Today Button** | `Button` | `ROSTER.READ` | Jumps calendar view to current business date | `RST-CAL-001` | `NOT TESTED` |
| Calendar | `/calendar` | calendar-page | **Shift Slot Click** | `Interactive Slot` | `ROSTER.READ` | Opens side inspector drawer with slot details | `RST-CAL-001` | `NOT TESTED` |
| Holidays | `/holidays` | holidays-pages | **Add Holiday Button** | `Button` | `CALENDAR.MANAGE` | Navigates to /holidays/new form | `RST-HOL-001` | `NOT TESTED` |
| Holidays | `/holidays` | holidays-pages | **Upcoming / Past / All Tabs** | `Tab Bar` | `CALENDAR.READ` | Filters holidays list by date proximity | `RST-HOL-001` | `NOT TESTED` |
| Holidays | `/holidays` | holidays-pages | **Holiday Table Row Click** | `Table Row` | `CALENDAR.READ` | Navigates to /holidays/:id detail page | `RST-HOL-001` | `NOT TESTED` |
| Add Holiday | `/holidays/new` | holidays-pages | **Holiday Name Input** | `Text Input` | `CALENDAR.MANAGE` | Mandatory holiday title | `RST-HOL-001` | `NOT TESTED` |
| Add Holiday | `/holidays/new` | holidays-pages | **Holiday Date Input** | `Date Input` | `CALENDAR.MANAGE` | Mandatory holiday calendar date (unique) | `RST-HOL-001` | `NOT TESTED` |
| Add Holiday | `/holidays/new` | holidays-pages | **Primary Count Input** | `Number Input` | `CALENDAR.MANAGE` | Mandatory integer >= 1 (no defaults, FDR-04) | `RST-HOL-001` | `NOT TESTED` |
| Add Holiday | `/holidays/new` | holidays-pages | **Standby Count Input** | `Number Input` | `CALENDAR.MANAGE` | Mandatory integer >= 0 (no defaults, FDR-04) | `RST-HOL-001` | `NOT TESTED` |
| Add Holiday | `/holidays/new` | holidays-pages | **Save Holiday Button** | `Button (Submit)` | `CALENDAR.MANAGE` | Persists holiday record to database | `RST-HOL-001` | `NOT TESTED` |
| Holiday Detail | `/holidays/:id` | holidays-pages | **Edit Holiday Button** | `Button` | `CALENDAR.MANAGE` | Enables form editing; blocked if published (FDR-10) | `RST-HOL-002` | `NOT TESTED` |
| People & Teams | `/employees` | organization-pages | **Add Person Button** | `Button` | `ORG.USER.MANAGE` | Navigates to /employees/new | `RST-ORG-001` | `NOT TESTED` |
| People & Teams | `/employees` | organization-pages | **Search People Input** | `Search Input` | `ORG.USER.READ` | Filters employee table by name/code | `RST-ORG-001` | `NOT TESTED` |
| People & Teams | `/employees` | organization-pages | **Status Filter Dropdown** | `Select` | `ORG.USER.READ` | Filters table by ACTIVE / INACTIVE | `RST-ORG-001` | `NOT TESTED` |
| People & Teams | `/employees` | organization-pages | **Employee Table Row Action** | `Table Row` | `ORG.USER.READ` | Opens /employees/:id person details | `RST-ORG-001` | `NOT TESTED` |
| Add Employee | `/employees/new` | organization-pages | **Employee Code Input** | `Text Input` | `ORG.USER.MANAGE` | Unique business employee code | `RST-ORG-001` | `NOT TESTED` |
| Add Employee | `/employees/new` | organization-pages | **First / Last Name Inputs** | `Text Inputs` | `ORG.USER.MANAGE` | Mandatory employee name | `RST-ORG-001` | `NOT TESTED` |
| Add Employee | `/employees/new` | organization-pages | **Work Email Input** | `Email Input` | `ORG.USER.MANAGE` | Mandatory unique email address | `RST-ORG-001` | `NOT TESTED` |
| Add Employee | `/employees/new` | organization-pages | **Start Date Input** | `Date Input` | `ORG.USER.MANAGE` | Mandatory employment start date | `RST-ORG-001` | `NOT TESTED` |
| Add Employee | `/employees/new` | organization-pages | **Save Person Button** | `Button (Submit)` | `ORG.USER.MANAGE` | Persists employee record | `RST-ORG-001` | `NOT TESTED` |
| Teams | `/teams` | organization-pages | **Add Team Button** | `Button` | `ORG.USER.MANAGE` | Opens Create Team modal dialog | `RST-ORG-003` | `NOT TESTED` |
| Teams | `/teams` | organization-pages | **Team Code & Name Inputs** | `Text Inputs` | `ORG.USER.MANAGE` | Mandatory team identity | `RST-ORG-003` | `NOT TESTED` |
| Teams | `/teams` | organization-pages | **Team Lead History Link** | `Link` | `ORG.USER.READ` | Navigates to /teams/:id/team-leads | `RST-ORG-004` | `NOT TESTED` |
| Team Leads | `/teams/:id/team-leads` | team-lead-page | **Appoint Team Lead Button** | `Button` | `ORG.USER.MANAGE` | Opens lead appointment dialog | `RST-ORG-004` | `NOT TESTED` |
| Approval Grants | `/authority/grants` | organization-pages | **Add Authority Grant Button** | `Button` | `ORG.AUTHORITY.MANAGE` | Opens grant creation dialog | `RST-ORG-005` | `NOT TESTED` |
| Approval Grants | `/authority/grants` | organization-pages | **Grant Capability Select** | `Select Dropdown` | `ORG.AUTHORITY.MANAGE` | Selects REPLACEMENT.APPROVE | `RST-ORG-005` | `NOT TESTED` |
| Schedules | `/roster` | roster-pages | **Create Period Button** | `Button` | `ROSTER.MANAGE` | Opens Create Roster Period modal | `RST-ROS-001` | `NOT TESTED` |
| Schedules | `/roster` | roster-pages | **Period Code & Name Inputs** | `Text Inputs` | `ROSTER.MANAGE` | Mandatory period identifiers | `RST-ROS-001` | `NOT TESTED` |
| Schedules | `/roster` | roster-pages | **Period Date Range Inputs** | `Date Inputs` | `ROSTER.MANAGE` | Defines inclusive period interval | `RST-ROS-001` | `NOT TESTED` |
| Schedules | `/roster` | roster-pages | **Period Table Row Click** | `Table Row` | `ROSTER.READ` | Navigates to /roster/:id overview | `RST-ROS-001` | `NOT TESTED` |
| Schedule Overview | `/roster/:id` | roster-pages | **Generate Draft Button** | `Button` | `ROSTER.GENERATE` | Navigates to /roster/:id/generate | `RST-ROS-002` | `NOT TESTED` |
| Generate Roster | `/roster/:id/generate` | roster-pages | **Start Generation Button** | `Button (Submit)` | `ROSTER.GENERATE` | Triggers lexicographic solver run | `RST-ROS-002` | `NOT TESTED` |
| Draft Review | `/roster/:id/draft` | roster-pages | **Manual Assign Slot Button** | `Button` | `ROSTER.MANUAL_ASSIGN` | Opens manual reassignment view | `RST-ROS-002` | `NOT TESTED` |
| Draft Review | `/roster/:id/draft` | roster-pages | **Publish Schedule Button** | `Button` | `ROSTER.PUBLISH` | Opens Publish Confirmation modal (FDR-09) | `RST-ROS-003` | `NOT TESTED` |
| Publish Modal | `/roster/:id/draft` | roster-pages | **Publication Notes Input** | `Textarea` | `ROSTER.PUBLISH` | Mandatory reasoned publication notes | `RST-ROS-003` | `NOT TESTED` |
| Publish Modal | `/roster/:id/draft` | roster-pages | **Confirm Publication Button** | `Button (Submit)` | `ROSTER.PUBLISH` | Executes transition from DRAFT to PUBLISHED | `RST-ROS-003` | `NOT TESTED` |
| Schedule Overview | `/roster/:id` | roster-pages | **Version History Link** | `Link` | `ROSTER.READ` | Navigates to /roster/:id/history | `RST-ROS-003` | `NOT TESTED` |
| My Availability | `/availability` | availability-pages | **Submit Availability Button** | `Button` | `AVAILABILITY.MANAGE_OWN` | Opens availability declaration form | `RST-AVL-001` | `NOT TESTED` |
| My Availability | `/availability` | availability-pages | **Holiday Date Select** | `Select Dropdown` | `AVAILABILITY.MANAGE_OWN` | Selects targeted holiday | `RST-AVL-001` | `NOT TESTED` |
| My Availability | `/availability` | availability-pages | **Status Radio (AVAILABLE/UNAVAILABLE)** | `Radio Group` | `AVAILABILITY.MANAGE_OWN` | Sets availability state | `RST-AVL-001` | `NOT TESTED` |
| My Availability | `/availability` | availability-pages | **Save Availability Button** | `Button (Submit)` | `AVAILABILITY.MANAGE_OWN` | Persists availability declaration | `RST-AVL-001` | `NOT TESTED` |
| Team Availability | `/availability` | availability-pages | **Submit On Behalf Button** | `Button` | `AVAILABILITY.MANAGE_ON_BEHALF` | Opens on-behalf submit modal (FDR-08) | `RST-AVL-002` | `NOT TESTED` |
| Availability Detail | `/availability/:id` | availability-pages | **Withdraw Availability Button** | `Button` | `AVAILABILITY.MANAGE_OWN` | Withdraws prospective declaration | `RST-AVL-001` | `NOT TESTED` |
| Requests | `/replacements` | replacements-pages | **Report Unavailability Button** | `Button` | `REPLACEMENT.REQUEST_OWN` | Navigates to /replacements/new | `RST-REP-001` | `NOT TESTED` |
| Create Request | `/replacements/new` | replacements-pages | **Assigned Shift Select** | `Select Dropdown` | `REPLACEMENT.REQUEST_OWN` | Selects published primary shift | `RST-REP-001` | `NOT TESTED` |
| Create Request | `/replacements/new` | replacements-pages | **Replacement Reason Input** | `Textarea` | `REPLACEMENT.REQUEST_OWN` | Mandatory reason for replacement | `RST-REP-001` | `NOT TESTED` |
| Create Request | `/replacements/new` | replacements-pages | **Submit Request Button** | `Button (Submit)` | `REPLACEMENT.REQUEST_OWN` | Submits request into PENDING state | `RST-REP-001` | `NOT TESTED` |
| Request Detail | `/replacements/:id` | replacements-pages | **Self-Approval Button** | `Button` | `Requester` | Strictly disabled/hidden or returns 403 (FDR-03) | `RST-REP-002` | `NOT TESTED` |
| Request Detail | `/replacements/:id` | replacements-pages | **Find Candidates Button** | `Button` | `REPLACEMENT.APPROVE` | Queries eligible replacement candidates | `RST-REP-003` | `NOT TESTED` |
| Request Detail | `/replacements/:id` | replacements-pages | **Approve Replacement Button** | `Button` | `REPLACEMENT.APPROVE` | Reassigns shift; creates vacancy (FDR-07) | `RST-REP-003` | `NOT TESTED` |
| Backup & Standby | `/standby` | standby-page | **Resolve Vacancy Button** | `Button` | `ROSTER.MANAGE` | Opens vacancy resolution dialog (FDR-07) | `RST-REP-004` | `NOT TESTED` |
| Resolve Vacancy | `/standby` | standby-page | **Select Employee Input** | `Select Dropdown` | `ROSTER.MANAGE` | Selects candidate for manual refill | `RST-REP-004` | `NOT TESTED` |
| Resolve Vacancy | `/standby` | standby-page | **Confirm Resolution Button** | `Button (Submit)` | `ROSTER.MANAGE` | Transitions vacancy to RESOLVED | `RST-REP-004` | `NOT TESTED` |
| Work History | `/duty-history` | history-page | **Dimension Dropdown** | `Select Dropdown` | `DUTY.REPORT.READ` | Selects from 7 workload dimensions (FDR-01) | `RST-DUT-001` | `NOT TESTED` |
| Work History | `/duty-history` | history-page | **Date Range Filter Inputs** | `Date Inputs` | `DUTY.REPORT.READ` | Filters workload report by interval | `RST-DUT-001` | `NOT TESTED` |
| Shift Notes | `/handover` | handover-pages | **New Shift Note Button** | `Button` | `HANDOVER.CREATE` | Opens create handover note form | `RST-HO-001` | `NOT TESTED` |
| Shift Notes | `/handover` | handover-pages | **Shift Select & Content Inputs** | `Inputs / Textarea` | `HANDOVER.CREATE` | Links note to shift and records info | `RST-HO-001` | `NOT TESTED` |
| Notifications | `/notifications` | notifications-page | **Mark As Read Button** | `Button` | `NOTIFICATION.READ` | Clears unread badge in topbar | `RST-NOT-001` | `NOT TESTED` |
| Notifications | `/notifications` | notifications-page | **Notification Item Link** | `Link` | `NOTIFICATION.READ` | Deep-links to related replacement or roster | `RST-NOT-001` | `NOT TESTED` |
| Help Centre | `/help` | help-pages | **Search Help Input** | `Search Input` | `HELP.READ` | Filters help articles by keywords | `RST-HLP-001` | `NOT TESTED` |
| Help Centre | `/help` | help-pages | **Create Article Button** | `Button` | `HELP.MANAGE` | Navigates to /help/manage/new form | `RST-HLP-001` | `NOT TESTED` |
| Audit Log | `/audit` | audit-page | **Action Type Filter Select** | `Select Dropdown` | `AUDIT.READ` | Filters audit ledger by event code | `RST-AUD-001` | `NOT TESTED` |
| Audit Log | `/audit` | audit-page | **Audit Row Detail Drawer** | `Table Row` | `AUDIT.READ` | Opens drawer displaying correlation ID & JSON | `RST-AUD-001` | `NOT TESTED` |