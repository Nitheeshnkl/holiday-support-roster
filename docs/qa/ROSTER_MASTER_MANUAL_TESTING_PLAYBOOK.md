# Holiday Support Roster — Master Manual Testing Playbook

> **Document ID:** ROSTER-QA-PLAYBOOK-001  
> **Version:** 1.0.0-PROD-RC  
> **Target Audience:** Google Gemini Autonomous QA Agent / Manual QA Engineers  
> **Execution Engine:** Playwright Browser Automation + Visual/DOM Human-like Inspection  
> **Target Application:** Holiday Support Roster Web Application (`http://localhost:4174`)  
> **Backend API:** Spring Boot 3.4.3 / Java 21 REST API (`http://127.0.0.1:8080/api/v2`)  
> **Database:** Local MySQL Community Server (`holiday_roster_dev`)  
> **Author:** Senior QA Architect & Browser Testing Strategist  

---

## 1. Project & Application Overview

The **Holiday Support Roster Management System** is an enterprise-grade internal platform designed to schedule support engineers during company holidays. 

The system implements strict business and architectural invariants:
- **Authoritative Invariants:** 18 Confirmed Business Decisions (FDR-01 through FDR-18).
- **Core Allocation Principle:** Deterministic lexicographic fairness optimization (hard availability constraints -> minimize effective published primary shifts -> maximize same-team pairings -> maximize recency -> stable hash tie-breaker). Standby shifts earn no primary credit.
- **Two-Person Rule (FDR-09):** Roster generation creates `DRAFT` versions. Publication requires an explicit, separate managerial action with optimistic locking (`If-Match` ETag).
- **Strict Approval Recusal (FDR-03):** Requesters and affected shift assignees are forbidden from approving their own replacement requests; self-approvals strictly return HTTP `403 Forbidden`.
- **Standby Vacancies (FDR-07):** Standby activation promotes a standby engineer to primary, creating an unresolved vacancy. Auto-refill is prohibited; vacancies require explicit manager selection.
- **Explicit Staffing (FDR-04):** Every holiday mandates explicit `primaryCount >= 1` and `standbyCount >= 0`. Silent defaults are rejected.
- **Role Scoping:** Roles (`ADMIN`, `TEAM_LEAD`, `MEMBER`) combined with scopes (`ORG`, `TEAM:<id>`, `OWN:<id>`) and fine-grained capability grants (e.g. `REPLACEMENT.APPROVE`, `ORG.AUTHORITY.MANAGE`).
- **Security Defaults:** Same-origin session cookies (`JSESSIONID`, `HttpOnly`, `SameSite=Lax`), double-submit CSRF tokens (`X-XSRF-TOKEN`), login throttling buckets, and append-only immutable audit tracking (`audit_event`).

---

## 2. QA Strategy & Autonomous Browser Testing Approach

Gemini will act as an autonomous human QA tester operating through Playwright:
1. **Visual & Functional Dual-Verification:** For every test step, observe both functional outcome (DOM mutation, network response) and visual presentation (layout stability, alerts, badge updates, error recovery).
2. **Evidence-Based Validation:** A test step passes ONLY when visual proof or DOM verification confirms the expected state. Never assume success based on lack of error messages alone.
3. **Real Mode Priority:** All operational workflows must be executed against the real Spring Boot backend and MySQL database on `http://localhost:4174` (with `mockMode: false`). Mock mode (`?mock=1`) is reserved exclusively for isolated boundary comparison.
4. **No Destructive Bypasses:** Gemini must never manipulate DOM properties or call private API endpoints to bypass UI barriers. If a button is disabled or a route yields 403, report that as the verified behavioral result.

---

## 3. Potential Testing Risks and Known Implementation Gaps

During architectural audit of the codebase, the following technical constraints were identified for Gemini's guidance:
1. **Java 21 Compiler Flag:** The backend `pom.xml` sets `<maven.compiler.release>25`. When running on JDK 21 environments, the backend must be started with `-Dmaven.compiler.release=21 -Djava.version=21`.
2. **Date Constraint Isolation:** MySQL tables `holiday` and `roster_period` enforce strict uniqueness on `holiday_date` and non-overlapping date ranges. Test cases generating new holidays or roster periods must use dedicated test dates (e.g. `2027-02-01` onwards) to avoid 409 Conflict with pre-existing acceptance records.
3. **Hardcoded Playwright Path in Harness:** `frontend/tests/e2e/lib/harness.mjs` contains a local macOS fallback path. When executing Playwright directly in Node on other systems, pass `PLAYWRIGHT_PATH` in the environment.
4. **Email Delivery External Dependency:** Invitations and password reset emails write to `notification_outbox`. Real SMTP transmission requires an external mail host; for browser testing, token activation URLs are extracted via `account_action_token` or API responses.

---

## 4. Complete Application Inventory

### 4.1 Routes and Pages (38 Active Routes)
- `/login`, `/forgot-password`, `/reset-password`, `/activate`, `/session-expired`, `/unauthorized`, `/unavailable`
- `/`, `/calendar`, `/account`
- `/availability`, `/availability/:id`
- `/holidays`, `/holidays/new`, `/holidays/:id`
- `/employees`, `/employees/new`, `/employees/:id`, `/employees/:id/edit`
- `/teams`, `/teams/:id/team-leads`
- `/authority/grants`
- `/roster`, `/roster/:id`, `/roster/:id/draft`, `/roster/:id/generate`, `/roster/:id/history`, `/roster/:id/versions/:vId/assign`, `/roster/:id/versions/:vId/publish`
- `/replacements`, `/replacements/new`, `/replacements/:id`
- `/standby`, `/duty-history`, `/handover`, `/handover/:id`
- `/notifications`, `/help`, `/help/manage/new`, `/help/manage/:id/edit`, `/help/:id`, `/audit`

### 4.2 Interactive Elements Summary
- **Action Buttons:** 63 buttons across all modules
- **Form Groups & Inputs:** 33 forms with 117 accessible `createField` input controls
- **Data Tables:** 22 responsive `createDataTable` instances
- **Modal Dialogs:** 15 accessible dialogs (`openModal` and `confirmDialog`)
- **Navigation:** 12 primary sidebar sections, header search, notification counter, walkthrough tour

---

## 5. Detailed Test Case Specifications


## Phase 0 & 1 — Environment Preflight & Authentication Testing

### Test Case: RST-AUTH-001 — Valid Admin Login & Session Bootstrap
- **Test ID:** `RST-AUTH-001`
- **Module:** Authentication
- **Feature:** Valid Admin Login & Session Bootstrap
- **Test type:** Functional / Security
- **Priority:** Critical
- **Role required:** `Unauthenticated -> ADMIN`
- **Preconditions:** Application preview server running on port 4174; backend running on port 8080.
- **Test data:** Username: `admin`, Password: `AdminRoster#2026`
- **Starting page:** `/login`
- **Steps:**
  1. Open browser at http://localhost:4174/login.
  2. Inspect login form fields and labels.
  3. Enter valid username and password.
  4. Click 'Sign in' button.
- **Expected result after each important step:**
  - *Step 1:* Page loads with title 'Sign in', username and password inputs visible.
  - *Step 2:* Inputs accept text without masking username; password masked.
  - *Step 3:* Submit button enters loading state.
  - *Step 4:* Redirects to '/'.
- **Final expected result:** Dashboard page loads, user profile shows 'Admin User' with role badge 'ADMIN'. Session cookie `JSESSIONID` and `XSRF-TOKEN` established.
- **Persistence verification:** Reload page at '/'; session remains intact without re-authenticating.
- **Evidence to capture:** Capture screenshot of Dashboard with role badge.
- **Failure conditions:** Redirect fails, error alert displays, or session cookie missing.
- **Cleanup requirements:** None (keeps admin session).
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** Use selector `input[name='username']`, `input[name='password']`, `button[type='submit']`.

---

### Test Case: RST-AUTH-002 — Invalid Login Credentials & Generic Error Alert
- **Test ID:** `RST-AUTH-002`
- **Module:** Authentication
- **Feature:** Invalid Login Credentials & Generic Error Alert
- **Test type:** Negative / Security
- **Priority:** High
- **Role required:** `Unauthenticated`
- **Preconditions:** User is logged out.
- **Test data:** Username: `admin`, Password: `WrongPassword#2026`
- **Starting page:** `/login`
- **Steps:**
  1. Navigate to /login.
  2. Enter invalid password.
  3. Click 'Sign in'.
- **Expected result after each important step:**
  - *Step 1:* Form rendered.
  - *Step 2:* Values entered.
  - *Step 3:* Submit initiates POST /api/v2/session/login.
- **Final expected result:** Non-enumerating error alert appears: 'Invalid credentials or locked account.' Form re-enabled without disclosing account existence.
- **Persistence verification:** Refresh page; form resets to clean state.
- **Evidence to capture:** Capture screenshot of error alert.
- **Failure conditions:** Server returns 200, enumeration reveals user existence, or button remains disabled.
- **Cleanup requirements:** None.
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** Verify alert with `.alert--error` or `[role='alert']` contains generic wording.

---

### Test Case: RST-AUTH-003 — Password Length & Byte Boundaries (FDR-13)
- **Test ID:** `RST-AUTH-003`
- **Module:** Authentication
- **Feature:** Password Length & Byte Boundaries (FDR-13)
- **Test type:** Negative / Validation
- **Priority:** High
- **Role required:** `Unauthenticated`
- **Preconditions:** At /reset-password or /activate with valid action token.
- **Test data:** Passwords: 11 chars, 12 chars, 73 bytes.
- **Starting page:** `/reset-password`
- **Steps:**
  1. Enter password with 11 characters.
  2. Observe validation.
  3. Enter password with 12 characters.
  4. Enter multi-byte UTF-8 string exceeding 72 bytes.
- **Expected result after each important step:**
  - *Step 1:* Inline error: password must be at least 12 characters.
  - *Step 2:* Error clears, valid indicator shown.
  - *Step 3:* Inline error: password exceeds 72 UTF-8 bytes.
- **Final expected result:** Form strictly enforces >= 12 characters and <= 72 UTF-8 bytes without arbitrary composition rules.
- **Persistence verification:** Valid password allows form submission.
- **Evidence to capture:** Capture screenshot of boundary validation messages.
- **Failure conditions:** 11-character password accepted or 72-byte restriction ignored.
- **Cleanup requirements:** None.
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** FDR-13 mandates: at least 12 characters, max 72 bytes (BCrypt limit), no composition rules.

---

### Test Case: RST-AUTH-004 — Sign Out & Session Invalidation
- **Test ID:** `RST-AUTH-004`
- **Module:** Authentication
- **Feature:** Sign Out & Session Invalidation
- **Test type:** Functional / Security
- **Priority:** Critical
- **Role required:** `ADMIN`
- **Preconditions:** User logged in as ADMIN.
- **Test data:** N/A
- **Starting page:** `/`
- **Steps:**
  1. Click user profile button in top navigation bar.
  2. Click 'Sign out' in dropdown menu.
  3. Attempt browser back button navigation.
- **Expected result after each important step:**
  - *Step 1:* Dropdown menu opens showing Account & Security and Sign out.
  - *Step 2:* POST /api/v2/session/logout executed, redirected to /login.
  - *Step 3:* Navigating back redirects immediately to /login.
- **Final expected result:** User session terminated, `JSESSIONID` invalidated, private views blocked.
- **Persistence verification:** Direct navigation to `/roster` or `/employees` redirects to `/login`.
- **Evidence to capture:** Capture screenshot of /login after sign out.
- **Failure conditions:** Session persists after logout or back button reveals cached private views.
- **Cleanup requirements:** Re-authenticate as admin for subsequent tests.
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** Verify localStorage has zero stored auth tokens (session lives strictly in HTTP cookie).

---

## Phase 2 — UI Inventory, Navigation & Shell Testing

### Test Case: RST-NAV-001 — Admin Sidebar Navigation & Landmark Integrity
- **Test ID:** `RST-NAV-001`
- **Module:** Navigation
- **Feature:** Admin Sidebar Navigation & Landmark Integrity
- **Test type:** UI / Accessibility
- **Priority:** High
- **Role required:** `ADMIN`
- **Preconditions:** Logged in as ADMIN.
- **Test data:** N/A
- **Starting page:** `/`
- **Steps:**
  1. Observe sidebar navigation sections: Workspace, Scheduling, Team & Operations.
  2. Verify each navigation link: Overview, Schedule Calendar, My availability, Schedules, Holidays, Requests, Backup & Standby, People & Teams, Approval Authority, Work History, Shift Notes, Audit Log, Help Centre.
  3. Click each navigation link in sequence.
  4. Verify active link highlight.
- **Expected result after each important step:**
  - *Step 1:* All 3 sections visible.
  - *Step 2:* All 12 items present with icons.
  - *Step 3:* Each page renders matching route and title.
  - *Step 4:* Active item receives aria-current='page' and .nav-item--active class.
- **Final expected result:** All navigation routes accessible without page reloads (SPA navigation) or JavaScript console errors.
- **Persistence verification:** Refresh on any route; page rehydrates correctly.
- **Evidence to capture:** Capture screenshot of full expanded sidebar navigation.
- **Failure conditions:** Link missing, 404/500 error on click, or active state not updated.
- **Cleanup requirements:** None.
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** Inspect `<nav aria-label='Main'>` and `<main id='main-content'>`.

---

### Test Case: RST-NAV-002 — Quick-Jump Bar (Ctrl+K) & Filtered Navigation
- **Test ID:** `RST-NAV-002`
- **Module:** Navigation
- **Feature:** Quick-Jump Bar (Ctrl+K) & Filtered Navigation
- **Test type:** UI / UX
- **Priority:** Medium
- **Role required:** `ADMIN`
- **Preconditions:** Logged in as ADMIN.
- **Test data:** Query: 'Holidays'
- **Starting page:** `/`
- **Steps:**
  1. Press Ctrl+K or click Search/Jump bar in header.
  2. Type 'Holidays'.
  3. Press Enter or click result.
- **Expected result after each important step:**
  - *Step 1:* Quick jump modal opens.
  - *Step 2:* Search filters target pages to 'Holidays'.
  - *Step 3:* Modal closes and routes to /holidays.
- **Final expected result:** Quick jump enables rapid keyboard-driven navigation across all permitted routes.
- **Persistence verification:** URL updates to `/holidays`.
- **Evidence to capture:** Capture screenshot of open quick jump modal.
- **Failure conditions:** Modal fails to open or navigation fails.
- **Cleanup requirements:** None.
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** Selector: `[data-action='quick-jump']` or input in search header.

---

## Phase 3 — Module-by-Module Functional Testing

### Test Case: RST-ORG-001 — Employee Creation with Mandatory Fields
- **Test ID:** `RST-ORG-001`
- **Module:** Organization
- **Feature:** Employee Creation with Mandatory Fields
- **Test type:** Functional
- **Priority:** Critical
- **Role required:** `ADMIN`
- **Preconditions:** Admin logged in; on /employees page.
- **Test data:** Code: `QA_EMP_101`, Name: `David Miller`, Email: `david.miller@qa.local`, Start Date: `2026-11-01`
- **Starting page:** `/employees`
- **Steps:**
  1. Click 'Add person' button (`/employees/new`).
  2. Fill in Employee Code, First Name, Last Name, Work Email, Employment Start Date.
  3. Click 'Save person' button.
- **Expected result after each important step:**
  - *Step 1:* Form renders with required markers on mandatory fields.
  - *Step 2:* Inputs accept valid values.
  - *Step 3:* POST /api/v2/employees succeeds with 201 Created.
- **Final expected result:** Redirects to `/employees/:id` showing new employee details, active status badge, and audit entry.
- **Persistence verification:** Navigate back to `/employees`; new employee appears in data table.
- **Evidence to capture:** Capture screenshot of Employee Details page.
- **Failure conditions:** Form submission fails, validation blocks valid input, or list does not update.
- **Cleanup requirements:** Keep employee for subsequent team membership tests.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** Selector: `input[name='employeeCode']`, `input[name='firstName']`, `input[name='workEmail']`.

---

### Test Case: RST-ORG-002 — Duplicate Employee Code Rejection (409 Conflict)
- **Test ID:** `RST-ORG-002`
- **Module:** Organization
- **Feature:** Duplicate Employee Code Rejection (409 Conflict)
- **Test type:** Negative / Validation
- **Priority:** High
- **Role required:** `ADMIN`
- **Preconditions:** Employee `QA_EMP_101` exists.
- **Test data:** Code: `QA_EMP_101` (duplicate), Email: `david.diff@qa.local`
- **Starting page:** `/employees/new`
- **Steps:**
  1. Navigate to /employees/new.
  2. Enter existing code `QA_EMP_101`.
  3. Fill other fields and click 'Save person'.
- **Expected result after each important step:**
  - *Step 1:* Form loads.
  - *Step 2:* Duplicate code entered.
  - *Step 3:* POST /api/v2/employees returns 409 Conflict.
- **Final expected result:** User-facing error alert appears indicating employee code already in use. Form data preserved for editing.
- **Persistence verification:** Page does not crash or navigate away.
- **Evidence to capture:** Capture screenshot of conflict error alert.
- **Failure conditions:** Duplicate created, unhandled 500 error, or form wiped.
- **Cleanup requirements:** None.
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** Assert `.alert--error` text contains conflict message.

---

### Test Case: RST-ORG-003 — Team Creation & Non-Overlapping Membership (FDR-07)
- **Test ID:** `RST-ORG-003`
- **Module:** Organization
- **Feature:** Team Creation & Non-Overlapping Membership (FDR-07)
- **Test type:** Functional / Business Rules
- **Priority:** Critical
- **Role required:** `ADMIN`
- **Preconditions:** Employee `QA_EMP_101` exists.
- **Test data:** Team Code: `QA_TEAM_A`, Name: `QA Alpha Squad`, Valid From: `2026-11-01`
- **Starting page:** `/teams`
- **Steps:**
  1. Click 'Add team' button.
  2. Fill Team Code, Team Name, Valid From.
  3. Submit modal form.
  4. In Team details, click 'Add member'.
  5. Select `QA_EMP_101`, Valid From: `2026-11-01`.
  6. Submit membership.
  7. Attempt to add `QA_EMP_101` to a second team for overlapping dates.
- **Expected result after each important step:**
  - *Step 1:* Team modal opens.
  - *Step 2:* Inputs valid.
  - *Step 3:* Team created and listed in table.
  - *Step 4:* Membership modal opens.
  - *Step 5:* Employee selected.
  - *Step 6:* Membership created.
  - *Step 7:* System rejects overlapping membership with error.
- **Final expected result:** FDR-07 strictly enforced: an employee has at most one active team membership on any business date.
- **Persistence verification:** Refresh team detail; member row displays with active badge.
- **Evidence to capture:** Capture screenshot of Team Members list and overlap rejection error.
- **Failure conditions:** Overlapping membership accepted without error.
- **Cleanup requirements:** Keep team for roster generation.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** Verify `ck_team_membership_dates` and `MembershipPolicy` rejection.

---

### Test Case: RST-ORG-004 — Appoint Team Lead with Interval Check
- **Test ID:** `RST-ORG-004`
- **Module:** Organization
- **Feature:** Appoint Team Lead with Interval Check
- **Test type:** Functional / Business Rules
- **Priority:** High
- **Role required:** `ADMIN`
- **Preconditions:** Team `QA_TEAM_A` exists with member `QA_EMP_101`.
- **Test data:** Member: `QA_EMP_101`, From: `2026-11-01`
- **Starting page:** `/teams`
- **Steps:**
  1. Open team detail for `QA_TEAM_A`.
  2. Navigate to Team Lead section or click 'Team Lead history'.
  3. Click 'Appoint Team Lead'.
  4. Select member `QA_EMP_101`.
  5. Submit appointment.
- **Expected result after each important step:**
  - *Step 1:* Team detail loaded.
  - *Step 2:* History view opened.
  - *Step 3:* Appointment dialog appears.
  - *Step 4:* Member selected.
  - *Step 5:* POST /api/v2/teams/:id/team-leads succeeds.
- **Final expected result:** Team lead appointed successfully; badge indicates primary contact for the team.
- **Persistence verification:** Team list displays lead's name in 'Team Lead' column.
- **Evidence to capture:** Capture screenshot of appointed Team Lead card.
- **Failure conditions:** Appointment fails or allows non-member to be appointed.
- **Cleanup requirements:** None.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** Verify employee has `TEAM_LEAD` role assigned.

---

### Test Case: RST-ORG-005 — Grant Approval Authority to Team Lead (FDR-03)
- **Test ID:** `RST-ORG-005`
- **Module:** Organization
- **Feature:** Grant Approval Authority to Team Lead (FDR-03)
- **Test type:** Functional / Security
- **Priority:** Critical
- **Role required:** `ADMIN`
- **Preconditions:** Team Lead account provisioned.
- **Test data:** Scope: `ORGANISATION` or `TEAM`, Capability: `REPLACEMENT.APPROVE`
- **Starting page:** `/authority/grants`
- **Steps:**
  1. Navigate to `/authority/grants`.
  2. Click 'Add authority grant'.
  3. Select grantee account (Team Lead).
  4. Choose capability `REPLACEMENT.APPROVE` and scope.
  5. Submit grant.
- **Expected result after each important step:**
  - *Step 1:* Grants table loaded.
  - *Step 2:* Grant form displayed.
  - *Step 3:* Grantee chosen.
  - *Step 4:* Capability selected.
  - *Step 5:* POST /api/v2/authorization/approval-grants succeeds.
- **Final expected result:** Grant row appears in table with active status. Grantee is now empowered to approve replacements within scope.
- **Persistence verification:** Refresh `/authority/grants`; grant persists.
- **Evidence to capture:** Capture screenshot of Approval Authority table.
- **Failure conditions:** Self-grant allowed (Admin granting themselves) or grant creation fails.
- **Cleanup requirements:** Keep grant for replacement workflow tests.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** FDR-03 invariant: Grantor cannot grant authority to their own account.

---

## Phase 3.2 — Holidays & Staffing Configuration

### Test Case: RST-HOL-001 — Create Holiday with Explicit Staffing Counts (FDR-04)
- **Test ID:** `RST-HOL-001`
- **Module:** Holidays
- **Feature:** Create Holiday with Explicit Staffing Counts (FDR-04)
- **Test type:** Functional / Business Rules
- **Priority:** Critical
- **Role required:** `ADMIN`
- **Preconditions:** Admin logged in; on /holidays.
- **Test data:** Name: `QA New Year Support`, Date: `2027-02-15`, Primary: `2`, Standby: `1`
- **Starting page:** `/holidays`
- **Steps:**
  1. Click 'Add holiday' button (`/holidays/new`).
  2. Enter Holiday Name and Date.
  3. Enter Primary Count = 2, Standby Count = 1.
  4. Click 'Save holiday'.
- **Expected result after each important step:**
  - *Step 1:* Add holiday form displayed with empty count fields.
  - *Step 2:* Values entered.
  - *Step 3:* Counts accepted without silent defaults.
  - *Step 4:* POST /api/v2/holidays succeeds with 201.
- **Final expected result:** Redirects to holiday detail; displays Primary=2, Standby=1, status=ACTIVE.
- **Persistence verification:** Navigate to `/holidays`; holiday listed in 'Upcoming' tab.
- **Evidence to capture:** Capture screenshot of Holiday Detail page.
- **Failure conditions:** Blank counts default silently, or Primary < 1 allowed.
- **Cleanup requirements:** Keep holiday for roster period.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** Selector: `input[name='primaryCount']`, `input[name='standbyCount']`.

---

### Test Case: RST-HOL-002 — Date Modification Blocked Post-Publication (FDR-10)
- **Test ID:** `RST-HOL-002`
- **Module:** Holidays
- **Feature:** Date Modification Blocked Post-Publication (FDR-10)
- **Test type:** Security / Business Rules
- **Priority:** Critical
- **Role required:** `ADMIN`
- **Preconditions:** Holiday is referenced in a PUBLISHED roster.
- **Test data:** Attempted Date: `2027-02-16`
- **Starting page:** `/holidays/:id`
- **Steps:**
  1. Open detail for published holiday.
  2. Click 'Edit holiday'.
  3. Change date to next day.
  4. Click 'Save holiday'.
- **Expected result after each important step:**
  - *Step 1:* Holiday detail opened.
  - *Step 2:* Edit form displayed.
  - *Step 3:* Date input altered.
  - *Step 4:* PUT /api/v2/holidays/:id returns 409 Conflict.
- **Final expected result:** System strictly blocks holiday date modification with error: 'Holiday cannot change date once referenced in published roster version.'
- **Persistence verification:** Original date remains unchanged in database.
- **Evidence to capture:** Capture screenshot of 409 Conflict alert.
- **Failure conditions:** Date change permitted after roster publication (corrupting snapshot).
- **Cleanup requirements:** None.
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** FDR-10 invariant: Holiday identity is stable post-publication.

---

## Phase 3.3 — Availability Reporting & On-Behalf Grants (FDR-05, FDR-08)

### Test Case: RST-AVL-001 — Employee Submits Own Availability Declaration
- **Test ID:** `RST-AVL-001`
- **Module:** Availability
- **Feature:** Employee Submits Own Availability Declaration
- **Test type:** Functional
- **Priority:** High
- **Role required:** `MEMBER`
- **Preconditions:** Logged in as Member.
- **Test data:** Date: `2027-02-15`, Status: `AVAILABLE`, Preference: `PREFER_PRIMARY`
- **Starting page:** `/availability`
- **Steps:**
  1. Navigate to `/availability`.
  2. Click 'Submit availability'.
  3. Select Holiday date `2027-02-15`.
  4. Select Status `AVAILABLE`.
  5. Click 'Save availability'.
- **Expected result after each important step:**
  - *Step 1:* Availability view rendered.
  - *Step 2:* Modal/form opens.
  - *Step 3:* Date selected.
  - *Step 4:* Options selected.
  - *Step 5:* POST /api/v2/availability returns 201.
- **Final expected result:** Availability card/row renders with green 'AVAILABLE' badge and timestamp.
- **Persistence verification:** Reload page; declaration persists.
- **Evidence to capture:** Capture screenshot of Availability dashboard.
- **Failure conditions:** Submission fails or status displays incorrectly.
- **Cleanup requirements:** None.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** Verify `recorded_at_utc` is stamped correctly.

---

### Test Case: RST-AVL-002 — Team Lead Submits On-Behalf Availability (FDR-08)
- **Test ID:** `RST-AVL-002`
- **Module:** Availability
- **Feature:** Team Lead Submits On-Behalf Availability (FDR-08)
- **Test type:** Functional / Business Rules
- **Priority:** High
- **Role required:** `TEAM_LEAD`
- **Preconditions:** Team Lead with on-behalf authority.
- **Test data:** Member: `QA_EMP_101`, Date: `2027-02-15`, Status: `UNAVAILABLE`
- **Starting page:** `/availability`
- **Steps:**
  1. Switch to 'Team availability' tab.
  2. Click 'Submit on behalf'.
  3. Select team member `QA_EMP_101`.
  4. Select Status `UNAVAILABLE` with reason 'Pre-approved annual leave'.
  5. Submit form.
- **Expected result after each important step:**
  - *Step 1:* Team tab loaded.
  - *Step 2:* On-behalf dialog opens.
  - *Step 3:* Member selected.
  - *Step 4:* Inputs valid.
  - *Step 5:* POST /api/v2/availability returns 201.
- **Final expected result:** Availability record recorded on behalf of member; displays 'Recorded by Team Lead' indicator.
- **Persistence verification:** Member login at `/availability` reflects UNAVAILABLE status.
- **Evidence to capture:** Capture screenshot of on-behalf submission result.
- **Failure conditions:** Submission blocked or audit attribution missing.
- **Cleanup requirements:** None.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** FDR-08: On-behalf availability must fall within valid grant interval.

---

## Phase 3.4 — Roster Lifecycle, Fairness & Two-Person Publishing

### Test Case: RST-ROS-001 — Create Roster Period Matching Holiday Dates
- **Test ID:** `RST-ROS-001`
- **Module:** Roster
- **Feature:** Create Roster Period Matching Holiday Dates
- **Test type:** Functional
- **Priority:** High
- **Role required:** `ADMIN`
- **Preconditions:** Holiday `2027-02-15` configured.
- **Test data:** Code: `QA_RP_2027_02`, Name: `February Holiday Roster`, Range: `2027-02-15` to `2027-02-15`
- **Starting page:** `/roster`
- **Steps:**
  1. Navigate to `/roster`.
  2. Click 'Create period' button.
  3. Enter Period Code, Name, Start Date, End Date.
  4. Submit form.
- **Expected result after each important step:**
  - *Step 1:* Roster periods list loaded.
  - *Step 2:* Modal opens.
  - *Step 3:* Inputs populated.
  - *Step 4:* POST /api/v2/roster-periods returns 201.
- **Final expected result:** New period appears in table with status `OPEN` and version count 0.
- **Persistence verification:** Click period row; navigates to `/roster/:id` overview.
- **Evidence to capture:** Capture screenshot of Roster Periods list.
- **Failure conditions:** Period creation fails or overlapping dates permitted.
- **Cleanup requirements:** Keep period for generation.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** Selector: `input[name='periodCode']`, `input[name='startDate']`.

---

### Test Case: RST-ROS-002 — Generate Draft Roster with Fairness Constraints (FDR-02, FDR-13)
- **Test ID:** `RST-ROS-002`
- **Module:** Roster
- **Feature:** Generate Draft Roster with Fairness Constraints (FDR-02, FDR-13)
- **Test type:** Functional / Business Rules
- **Priority:** Critical
- **Role required:** `ADMIN`
- **Preconditions:** Period `QA_RP_2027_02` open; Member 1 is UNAVAILABLE, Member 2 is AVAILABLE.
- **Test data:** Algorithm Version: `1`
- **Starting page:** `/roster/:id`
- **Steps:**
  1. Click 'Generate draft' button (`/roster/:id/generate`).
  2. Verify generation parameters and holiday slot requirements.
  3. Click 'Start generation' with idempotency token.
  4. Wait for solver completion.
- **Expected result after each important step:**
  - *Step 1:* Generate page loaded.
  - *Step 2:* Slots displayed.
  - *Step 3:* POST /api/v2/roster-periods/:id/generation-runs initiated.
  - *Step 4:* Solver completes in < 2 seconds.
- **Final expected result:** Draft Version 1 created. Fairness rule verified: Member 1 (`UNAVAILABLE`) is NOT assigned Primary slot; Member 2 (`AVAILABLE`) is assigned Primary slot.
- **Persistence verification:** Period overview displays Draft status with feasibility indicator 'FEASIBLE'.
- **Evidence to capture:** Capture screenshot of Generated Draft Slots table.
- **Failure conditions:** Unavailable employee assigned Primary, or infeasibility falsely reported.
- **Cleanup requirements:** Keep draft for publishing.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** FDR-02 & FDR-13: Lexicographic fairness constraint validation.

---

### Test Case: RST-ROS-003 — Two-Person Rule Publishing with ETag Concurrency (FDR-09, FDR-12)
- **Test ID:** `RST-ROS-003`
- **Module:** Roster
- **Feature:** Two-Person Rule Publishing with ETag Concurrency (FDR-09, FDR-12)
- **Test type:** Functional / Security
- **Priority:** Critical
- **Role required:** `ADMIN`
- **Preconditions:** Draft Version 1 generated.
- **Test data:** Notes: 'Approved for February support operations'
- **Starting page:** `/roster/:id`
- **Steps:**
  1. Navigate to draft review page (`/roster/:id/draft`).
  2. Click 'Publish schedule' button.
  3. In confirmation modal, review slot assignments and enter publication notes.
  4. Click 'Confirm publication'.
- **Expected result after each important step:**
  - *Step 1:* Draft review displayed.
  - *Step 2:* Publish modal opens with ETag captured.
  - *Step 3:* Notes entered.
  - *Step 4:* POST /api/v2/roster-versions/:id/publish succeeds with 200.
- **Final expected result:** Roster version transitions from `DRAFT` to `PUBLISHED`. Slots become immutable. Calendar updates to reflect published duties.
- **Persistence verification:** Direct GET `/roster/:id` displays version badge `PUBLISHED`.
- **Evidence to capture:** Capture screenshot of Published Roster page.
- **Failure conditions:** Publishing fails, allows re-publishing without version bump, or ignores ETag.
- **Cleanup requirements:** Keep published roster for replacement testing.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** FDR-09: Generation produces Draft; Publishing requires explicit secondary action.

---

## Phase 3.5 — Shift Replacements, Strict Recusal & Vacancies

### Test Case: RST-REP-001 — Assigned Employee Requests Shift Replacement
- **Test ID:** `RST-REP-001`
- **Module:** Replacements
- **Feature:** Assigned Employee Requests Shift Replacement
- **Test type:** Functional
- **Priority:** High
- **Role required:** `MEMBER`
- **Preconditions:** Employee is assigned Primary shift in published roster.
- **Test data:** Reason: 'Medical appointment', Urgency: 'NORMAL'
- **Starting page:** `/replacements/new`
- **Steps:**
  1. Log in as assigned employee.
  2. Navigate to `/replacements/new`.
  3. Select assigned holiday shift from dropdown.
  4. Enter replacement reason.
  5. Click 'Submit request'.
- **Expected result after each important step:**
  - *Step 1:* Form rendered with user's upcoming shifts.
  - *Step 2:* Shift selected.
  - *Step 3:* Inputs valid.
  - *Step 4:* POST /api/v2/replacement-requests returns 201.
- **Final expected result:** Request submitted with status `PENDING`. Assigned shift remains published and unchanged (FDR-05).
- **Persistence verification:** Replacement list under `/replacements` shows request in 'Pending' tab.
- **Evidence to capture:** Capture screenshot of Submitted Replacement Request detail.
- **Failure conditions:** Employee can request replacement for another employee's shift (ownership violation).
- **Cleanup requirements:** Keep request for recusal test.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** Ownership rule: Employees may request replacement ONLY for their own assignments.

---

### Test Case: RST-REP-002 — Requester Self-Approval Strictly Blocked with 403 (FDR-03 Recusal)
- **Test ID:** `RST-REP-002`
- **Module:** Replacements
- **Feature:** Requester Self-Approval Strictly Blocked with 403 (FDR-03 Recusal)
- **Test type:** Security / Business Rules
- **Priority:** Critical
- **Role required:** `MEMBER / ADMIN`
- **Preconditions:** Replacement request pending; requester logged in.
- **Test data:** N/A
- **Starting page:** `/replacements/:id`
- **Steps:**
  1. Log in as the requesting employee (even if holding Admin privileges).
  2. Navigate to `/replacements/:id`.
  3. Observe whether 'Approve' action is hidden or disabled.
  4. If accessible, click 'Approve' and confirm.
- **Expected result after each important step:**
  - *Step 1:* Request detail loaded.
  - *Step 2:* Approve button hidden or disabled.
  - *Step 3:* Action rejected.
  - *Step 4:* Backend returns HTTP 403 Forbidden with AccessDeniedException.
- **Final expected result:** FDR-03 Recusal strictly verified: Requesters and affected assignees CANNOT approve their own replacement request.
- **Persistence verification:** Request remains in `PENDING` status; assignment unchanged.
- **Evidence to capture:** Capture screenshot of 403 Forbidden alert or disabled control.
- **Failure conditions:** Self-approval succeeds (CRITICAL SECURITY FAILURE).
- **Cleanup requirements:** Keep request pending for manager approval.
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** Inspect `ReplacementService.java` recusal guard.

---

### Test Case: RST-REP-003 — Authorized Manager Approves Replacement & FDR-07 Vacancy Refill
- **Test ID:** `RST-REP-003`
- **Module:** Replacements
- **Feature:** Authorized Manager Approves Replacement & FDR-07 Vacancy Refill
- **Test type:** Functional / Business Rules
- **Priority:** Critical
- **Role required:** `TEAM_LEAD`
- **Preconditions:** Team Lead with `REPLACEMENT.APPROVE` authority; request pending.
- **Test data:** Selected replacement candidate: Standby engineer
- **Starting page:** `/replacements/:id`
- **Steps:**
  1. Log in as authorized Team Lead.
  2. Navigate to `/replacements/:id`.
  3. Click 'Find candidates' button.
  4. Select eligible candidate from query list.
  5. Click 'Approve replacement' with approval reason.
  6. Navigate to `/standby`.
- **Expected result after each important step:**
  - *Step 1:* Request detail loaded with approver controls.
  - *Step 2:* Eligible candidates displayed.
  - *Step 3:* Candidate selected.
  - *Step 4:* Request status transitions to `APPROVED`.
  - *Step 5:* Open standby vacancy created.
- **Final expected result:** Replacement approved: primary slot reassigned to candidate. Assignment change logged in `assignment_change`. Standby promotion creates unresolved vacancy in `standby_vacancy` without automated refill (FDR-07).
- **Persistence verification:** Work history reflects credit transfer to new primary assignee.
- **Evidence to capture:** Capture screenshot of Approved Replacement and Open Standby Vacancy.
- **Failure conditions:** Auto-refill occurs silently or replacement decision fails.
- **Cleanup requirements:** Keep vacancy for manual resolution test.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** FDR-07: Open vacancy requires explicit manager selection; no automatic refill.

---

### Test Case: RST-REP-004 — Manager Resolves Standby Vacancy Manually
- **Test ID:** `RST-REP-004`
- **Module:** Standby
- **Feature:** Manager Resolves Standby Vacancy Manually
- **Test type:** Functional / Business Rules
- **Priority:** High
- **Role required:** `ADMIN`
- **Preconditions:** Open standby vacancy exists.
- **Test data:** Selected Employee: `QA_EMP_101`, Reason: 'Manual squad balancing'
- **Starting page:** `/standby`
- **Steps:**
  1. Navigate to `/standby`.
  2. Locate open vacancy in Vacancies table.
  3. Click 'Resolve vacancy' button.
  4. In modal, select replacement employee and enter mandatory audit reason.
  5. Click 'Confirm resolution'.
- **Expected result after each important step:**
  - *Step 1:* Standby page loaded.
  - *Step 2:* Open vacancy listed.
  - *Step 3:* Resolve modal opens with candidate list.
  - *Step 4:* Employee selected.
  - *Step 5:* POST /api/v2/standby-vacancies/:id/resolve returns 200.
- **Final expected result:** Standby vacancy status updates from `OPEN` to `RESOLVED`. Selected employee assigned to standby slot.
- **Persistence verification:** Reload `/standby`; vacancy appears in resolved tab.
- **Evidence to capture:** Capture screenshot of Resolved Standby Vacancy.
- **Failure conditions:** Vacancy remains open or resolve action fails.
- **Cleanup requirements:** None.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** Selector: `button[data-action='resolve-vacancy']`.

---

## Phase 3.6 — Work History, Shift Handover & Audit Ledger

### Test Case: RST-DUT-001 — Query Workload Across 7 Dimensions (FDR-01)
- **Test ID:** `RST-DUT-001`
- **Module:** Duty History
- **Feature:** Query Workload Across 7 Dimensions (FDR-01)
- **Test type:** Functional / Analytics
- **Priority:** High
- **Role required:** `ADMIN`
- **Preconditions:** Published assignments and replacements exist.
- **Test data:** Dimension: `FUTURE_PUBLISHED_PRIMARY`
- **Starting page:** `/duty-history`
- **Steps:**
  1. Navigate to `/duty-history`.
  2. Select Dimension dropdown: `FUTURE_PUBLISHED_PRIMARY`.
  3. Click 'Apply filter'.
  4. Inspect employee shift counts and holiday breakdown.
- **Expected result after each important step:**
  - *Step 1:* Duty history view rendered with dimension selector.
  - *Step 2:* Dimension chosen.
  - *Step 3:* Data table populates with workload metrics.
  - *Step 4:* Workload credits match published primary assignments.
- **Final expected result:** FDR-01 verified: Standby shifts earn 0 primary credits; replacements correctly transferred credit from original to replacement assignee.
- **Persistence verification:** Switch dimension to `HISTORICAL_PRIMARY`; historical data renders correctly.
- **Evidence to capture:** Capture screenshot of Work History report.
- **Failure conditions:** Standby counted as primary credit or dimension filter crashes.
- **Cleanup requirements:** None.
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** Selector: `select[name='dimension']`.

---

### Test Case: RST-HO-001 — Create Shift Handover Note (FDR-08)
- **Test ID:** `RST-HO-001`
- **Module:** Handover
- **Feature:** Create Shift Handover Note (FDR-08)
- **Test type:** Functional
- **Priority:** Medium
- **Role required:** `MEMBER`
- **Preconditions:** Member has active/upcoming assignment.
- **Test data:** Title: 'Morning Shift Ticket Summary', Critical Items: 'P1 incident resolved'
- **Starting page:** `/handover`
- **Steps:**
  1. Navigate to `/handover`.
  2. Click 'New shift note'.
  3. Select assigned shift.
  4. Enter note title, summary, and checklist items.
  5. Click 'Save note'.
- **Expected result after each important step:**
  - *Step 1:* Handover list loaded.
  - *Step 2:* Create form rendered.
  - *Step 3:* Shift linked.
  - *Step 4:* Content populated.
  - *Step 5:* POST /api/v2/handover-reports succeeds.
- **Final expected result:** Handover note created with immutable timestamp; appears in shift notes table.
- **Persistence verification:** Click note row; detail drawer renders markdown content cleanly.
- **Evidence to capture:** Capture screenshot of Handover Note Detail.
- **Failure conditions:** Note creation fails or content improperly sanitized.
- **Cleanup requirements:** None.
- **Risk of execution:** `Data modifying`
- **Automation notes for Gemini:** FDR-08: Handover is assignment-linked and informational.

---

### Test Case: RST-AUD-001 — Inspect Immutable Audit Trail with Correlation IDs
- **Test ID:** `RST-AUD-001`
- **Module:** Audit
- **Feature:** Inspect Immutable Audit Trail with Correlation IDs
- **Test type:** Security / Audit
- **Priority:** High
- **Role required:** `ADMIN`
- **Preconditions:** Multiple actions performed (login, creation, publishing).
- **Test data:** Filter: Action `ROSTER_PUBLISHED`
- **Starting page:** `/audit`
- **Steps:**
  1. Navigate to `/audit`.
  2. Filter by Action Type or Entity Type.
  3. Inspect event rows: Timestamp, Actor, Action, Entity, Correlation ID.
  4. Click an event row to inspect JSON details drawer.
- **Expected result after each important step:**
  - *Step 1:* Audit log table loaded with recent events.
  - *Step 2:* Filter applied.
  - *Step 3:* Row displays valid UUID correlation ID.
  - *Step 4:* Drawer opens displaying before/after state.
- **Final expected result:** Audit trail provides complete, immutable traceability of all administrative and scheduling events.
- **Persistence verification:** Verify no edit or delete buttons exist on audit records (append-only ledger).
- **Evidence to capture:** Capture screenshot of Audit Log drawer.
- **Failure conditions:** Audit entries missing or correlation ID blank.
- **Cleanup requirements:** None.
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** Database table `audit_event` is granted `SELECT, INSERT` only.

---

## Phase 7 — UI/UX, Responsive & Accessibility Testing

### Test Case: RST-UX-001 — Responsive Layout Integrity Across Viewports
- **Test ID:** `RST-UX-001`
- **Module:** UI/UX
- **Feature:** Responsive Layout Integrity Across Viewports
- **Test type:** Visual / UX
- **Priority:** High
- **Role required:** `ADMIN`
- **Preconditions:** Logged in as ADMIN.
- **Test data:** Viewports: Desktop (1440x900), Tablet (820x1180), Mobile (390x844)
- **Starting page:** `/`
- **Steps:**
  1. Set viewport to 1440x900 (Desktop). Inspect sidebar, topbar, dashboard cards.
  2. Resize viewport to 820x1180 (Tablet). Verify sidebar collapses into icon/drawer mode.
  3. Resize viewport to 390x844 (Mobile). Verify mobile hamburger menu appears and cards stack vertically.
  4. Open calendar and data tables on mobile viewport.
- **Expected result after each important step:**
  - *Step 1:* Desktop layout spacious, no overflow.
  - *Step 2:* Tablet layout transitions smoothly.
  - *Step 3:* Mobile navigation toggles cleanly via hamburger button.
  - *Step 4:* Data tables provide horizontal scroll container without breaking page width.
- **Final expected result:** Application remains completely usable, readable, and visually coherent across all device sizes with zero horizontal page blowout.
- **Persistence verification:** No clipped buttons or overlapping labels at 390x844.
- **Evidence to capture:** Capture screenshots at 1440x900 and 390x844.
- **Failure conditions:** Horizontal scrollbar on body, overlapping elements, or inaccessible navigation.
- **Cleanup requirements:** Reset viewport to 1440x900.
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** Use Playwright `page.setViewportSize({ width: 390, height: 844 })`.

---

### Test Case: RST-A11Y-001 — Keyboard Navigation, Focus Traps & WCAG 2.2 Contrast
- **Test ID:** `RST-A11Y-001`
- **Module:** Accessibility
- **Feature:** Keyboard Navigation, Focus Traps & WCAG 2.2 Contrast
- **Test type:** Accessibility
- **Priority:** High
- **Role required:** `ADMIN`
- **Preconditions:** On `/` or `/holidays`.
- **Test data:** Keyboard Tab, Shift+Tab, Escape, Enter
- **Starting page:** `/holidays`
- **Steps:**
  1. Press Tab from address bar; verify skip-to-content link appears and functions.
  2. Navigate through interactive controls using Tab.
  3. Verify visible focus ring (`:focus-visible`) on all focused elements.
  4. Open a modal dialog; verify focus is trapped within dialog.
  5. Press Escape; verify dialog closes and focus restores to triggering button.
- **Expected result after each important step:**
  - *Step 1:* Skip link jumps focus to `<main id='main-content'>`.
  - *Step 2:* Focus moves sequentially through actionable elements.
  - *Step 3:* Focus indicator clearly visible with high contrast.
  - *Step 4:* Tab cycles only within modal.
  - *Step 5:* Modal closes and focus returns.
- **Final expected result:** WCAG 2.2 AA accessibility standards satisfied: landmarks, focus visibility, keyboard traps, and dialog escape restoration.
- **Persistence verification:** Inspect CSS design tokens for contrast ratios >= 4.5:1 on text.
- **Evidence to capture:** Capture screenshot of focused button showing outline.
- **Failure conditions:** Focus lost to background, modal cannot be closed via Escape, or invisible focus.
- **Cleanup requirements:** None.
- **Risk of execution:** `Safe`
- **Automation notes for Gemini:** Verify `frontend/js/components/dialog.js` focus restoration logic.

---
