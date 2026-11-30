# Holiday Support Roster — End-to-End Business Workflow Test Scenarios

> **Document ID:** ROSTER-QA-E2E-001  
> **Version:** 1.0.0-PROD-RC  
> **Target Audience:** Google Gemini Autonomous QA Agent  
> **Execution Strategy:** Sequential End-to-End Browser Automation via User Interface  
> **Target Application:** `http://localhost:4174` (Real Backend API Mode)  

---

## 1. Overview & Test Scenario Index

This document provides 10 exhaustive, production-grade end-to-end test scenarios designed to validate the complete business lifecycle of the Holiday Support Roster Management System.

Every scenario represents a cross-module, multi-role journey that mimics real-world enterprise operations from initial organization provisioning to roster publication, shift replacement, vacancy resolution, and audit tracking.

### Scenario Index:
1. **RST-E2E-01:** Initial Administrator Bootstrap, Employee Creation & Team Lead Authority Delegation
2. **RST-E2E-02:** Holiday Calendar Staffing Configuration & Explicit Slot Requirements (FDR-04)
3. **RST-E2E-03:** Multi-Member Availability Submission & Lead On-Behalf Management (FDR-05, FDR-08)
4. **RST-E2E-04:** Roster Period Setup & Lexicographic Fairness Allocation Run (FDR-02, FDR-13)
5. **RST-E2E-05:** Two-Person Rule Publication & Version Concurrency Locking (FDR-09, FDR-12)
6. **RST-E2E-06:** Shift Replacement Request & Proof of Mandatory Self-Approval Recusal (FDR-03)
7. **RST-E2E-07:** Authorized Manager Replacement Approval & Standby Promotion (FDR-07)
8. **RST-E2E-08:** Manager-Controlled Standby Vacancy Resolution (Manual Refill Verification)
9. **RST-E2E-09:** Shift Handover Documentation & In-App Notification Notification Delivery
10. **RST-E2E-10:** Comprehensive Audit Log Verification, Correlation IDs & Secure Logout

---

## 2. End-to-End Workflow Scenarios


### Scenario RST-E2E-01: Administrator Bootstrap, Organization Provisioning & Approval Authority
- **Scenario ID:** `RST-E2E-01`
- **Business Objective:** Verify the initial admin can log in, create a support team, add members, appoint a Team Lead, and grant approval authority.
- **Required Roles:** `ADMIN -> TEAM_LEAD`
- **Preconditions:** Application running on port 4174; database bootstrapped with initial admin.
- **Test Data:** Team: `QA_OPS_ALPHA` (Ops Squad Alpha); Lead: `QA_LEAD_01` (Elena Vance); Members: `QA_MEM_01` (Gordon), `QA_MEM_02` (Alyx).
- **Step-by-Step Browser Actions:**
  1. Navigate to `http://localhost:4174/login` and log in with admin credentials (`admin` / `AdminRoster#2026`).
  2. Navigate to `/employees` and click 'Add person'. Create Elena Vance (`QA_LEAD_01`, `elena.vance@qa.local`).
  3. Create Gordon Freeman (`QA_MEM_01`, `gordon.freeman@qa.local`) and Alyx Vance (`QA_MEM_02`, `alyx.vance@qa.local`).
  4. Navigate to `/teams` and click 'Add team'. Create team `QA_OPS_ALPHA` with Valid From `2026-11-01`.
  5. In team detail, add memberships for Elena, Gordon, and Alyx covering `2026-11-01` onward.
  6. In team detail, assign role `TEAM_LEAD` to Elena and appoint her as Team Lead.
  7. Navigate to `/authority/grants`, click 'Add authority grant', select Elena Vance, capability `REPLACEMENT.APPROVE`, scope `ORGANISATION`.
- **Expected Results:**
  - *Step 1:* Redirects to Dashboard; admin avatar shows 'Admin User' and 'ADMIN' role badge.
  - *Step 2:* Elena Vance created with status ACTIVE; detail page shows employee code QA_LEAD_01.
  - *Step 3:* Gordon and Alyx created and appear in People & Teams table.
  - *Step 4:* Team QA_OPS_ALPHA created and listed in Teams table.
  - *Step 5:* Team membership table lists all 3 members with active status.
  - *Step 6:* Team Lead card displays Elena Vance as primary contact.
  - *Step 7:* Authority grant created and visible in table with status ACTIVE.
- **Verification Points:** Confirm that Elena Vance has both `TEAM_LEAD` role and active `REPLACEMENT.APPROVE` authority grant in database.
- **Failure Conditions:** Employee creation fails, overlapping membership error falsely triggers, or grant creation is blocked.
- **Cleanup Considerations:** Retain organization data for subsequent scheduling workflows.

---

### Scenario RST-E2E-02: Holiday Calendar Definition & Mandatory Staffing Counts (FDR-04)
- **Scenario ID:** `RST-E2E-02`
- **Business Objective:** Verify that the administrator can register upcoming company holidays with explicit Primary and Standby counts without silent defaults.
- **Required Roles:** `ADMIN`
- **Preconditions:** Scenario E2E-01 completed; admin logged in.
- **Test Data:** Holiday: `QA Spring Festival Support`, Date: `2027-03-15`, Primary: `2`, Standby: `1`.
- **Step-by-Step Browser Actions:**
  1. Navigate to `/holidays` from sidebar navigation.
  2. Click 'Add holiday' button (`/holidays/new`).
  3. Leave Primary Count and Standby Count blank and attempt to submit.
  4. Observe validation error requiring explicit staffing counts (FDR-04).
  5. Enter Holiday Name: `QA Spring Festival Support`, Holiday Date: `2027-03-15`.
  6. Enter Primary Count = `2`, Standby Count = `1`.
  7. Click 'Save holiday' button.
- **Expected Results:**
  - *Step 1:* Holidays list renders with 'Upcoming', 'Past', and 'All' tabs.
  - *Step 2:* Add holiday form rendered with empty count fields.
  - *Step 3:* Form submission blocked with inline field errors.
  - *Step 4:* Validation enforces Primary >= 1 and Standby >= 0 without defaulting to 0 or 1.
  - *Step 5:* Fields accept valid inputs.
  - *Step 6:* Values populated.
  - *Step 7:* POST /api/v2/holidays succeeds with HTTP 201 Created.
- **Verification Points:** Holiday detail page displays Title, Date (2027-03-15), Primary=2, Standby=1, and status ACTIVE.
- **Failure Conditions:** Silent defaults applied, duplicate date permitted, or Primary=0 allowed.
- **Cleanup Considerations:** Retain holiday for roster period creation.

---

### Scenario RST-E2E-03: Availability Declarations & Lead On-Behalf Management (FDR-05, FDR-08)
- **Scenario ID:** `RST-E2E-03`
- **Business Objective:** Verify team members can declare own availability, and Team Leads can submit on-behalf declarations within approved grant intervals.
- **Required Roles:** `MEMBER -> TEAM_LEAD`
- **Preconditions:** Employees exist and have active user accounts.
- **Test Data:** Holiday date: `2027-03-15`. Gordon Freeman: UNAVAILABLE; Alyx Vance: AVAILABLE; Elena Vance: AVAILABLE.
- **Step-by-Step Browser Actions:**
  1. Log in as Gordon Freeman (`QA_MEM_01`).
  2. Navigate to `/availability` and click 'Submit availability'.
  3. Select date `2027-03-15`, status `UNAVAILABLE`, reason 'Family event'. Submit form.
  4. Log out and log in as Elena Vance (`QA_LEAD_01`, Team Lead).
  5. Navigate to `/availability` and click 'Team availability' tab.
  6. Click 'Submit on behalf', select Alyx Vance (`QA_MEM_02`), status `AVAILABLE`, preference `PREFER_PRIMARY`. Submit form.
  7. Submit own availability for Elena Vance as `AVAILABLE`.
- **Expected Results:**
  - *Step 1:* Gordon logs in; sees Member workspace.
  - *Step 2:* Availability form opens.
  - *Step 3:* Submission succeeds with 201; green badge displays UNAVAILABLE.
  - *Step 4:* Elena logs in; sees Team Lead scheduling controls.
  - *Step 5:* Team availability grid displays Gordon as UNAVAILABLE.
  - *Step 6:* On-behalf submission succeeds; record displays 'Recorded by Team Lead'.
  - *Step 7:* Elena's declaration persists with AVAILABLE status.
- **Verification Points:** Database `availability_record` table contains 3 records for date `2027-03-15` with matching statuses.
- **Failure Conditions:** On-behalf submission allowed outside team scope or submission modifies existing published shifts.
- **Cleanup Considerations:** Retain availability records for roster generation fairness check.

---

### Scenario RST-E2E-04: Roster Period Setup & Deterministic Fairness Allocation (FDR-02, FDR-13)
- **Scenario ID:** `RST-E2E-04`
- **Business Objective:** Verify roster period creation and automated lexicographic solver generation, proving that unavailable engineers are not assigned primary shifts.
- **Required Roles:** `ADMIN`
- **Preconditions:** Holiday `2027-03-15` configured with Primary=2, Standby=1. Gordon is UNAVAILABLE, Alyx and Elena are AVAILABLE.
- **Test Data:** Period Code: `QA_RP_2027_03`, Dates: `2027-03-15` to `2027-03-15`.
- **Step-by-Step Browser Actions:**
  1. Log in as Admin.
  2. Navigate to `/roster` and click 'Create period'.
  3. Enter Code `QA_RP_2027_03`, Name `Spring 2027 Roster`, Start: `2027-03-15`, End: `2027-03-15`. Submit form.
  4. Click on the newly created period row to enter `/roster/:id` overview.
  5. Click 'Generate draft' button.
  6. Verify candidate pool and holiday slot requirements (Primary=2, Standby=1).
  7. Click 'Start generation' with idempotency key.
- **Expected Results:**
  - *Step 1:* Admin logged in.
  - *Step 2:* Create period modal opens.
  - *Step 3:* POST /api/v2/roster-periods succeeds with 201 Created.
  - *Step 4:* Period overview displays status OPEN with 0 versions.
  - *Step 5:* Generate draft view renders slot preview table.
  - *Step 6:* Requirements display 2 Primary slots and 1 Standby slot for 2027-03-15.
  - *Step 7:* Solver completes in < 2 seconds; redirects to Draft Review.
- **Verification Points:** Draft Version 1 created. Fairness check: Alyx and Elena are assigned to the 2 Primary slots; Gordon Freeman (`UNAVAILABLE`) is NOT assigned to Primary.
- **Failure Conditions:** Gordon assigned Primary slot despite UNAVAILABLE declaration, or generation crashes.
- **Cleanup Considerations:** Retain draft version for publication workflow.

---

### Scenario RST-E2E-05: Two-Person Rule Publication & Concurrency Protection (FDR-09, FDR-12)
- **Scenario ID:** `RST-E2E-05`
- **Business Objective:** Verify that publishing is an explicit secondary managerial action that converts a Draft to Published, locks slots, and updates calendar schedules.
- **Required Roles:** `ADMIN`
- **Preconditions:** Draft Version 1 exists in period `QA_RP_2027_03`.
- **Test Data:** Publication Notes: 'Approved by Support Director for Spring 2027'.
- **Step-by-Step Browser Actions:**
  1. Navigate to `/roster/:id/draft`.
  2. Inspect assigned slots and verify candidate pairings.
  3. Click 'Publish schedule' button.
  4. In the modal dialog, observe the current version ETag and enter publication notes.
  5. Click 'Confirm publication' button.
  6. Navigate to `/calendar` and inspect March 15, 2027.
- **Expected Results:**
  - *Step 1:* Draft slots review renders with editable slot controls.
  - *Step 2:* Slot breakdown matches holiday staffing requirements.
  - *Step 3:* Publish confirmation modal opens.
  - *Step 4:* Modal displays ETag and requires mandatory audit notes.
  - *Step 5:* POST /api/v2/roster-versions/:id/publish returns 200 OK.
  - *Step 6:* Calendar view renders March 15 with published Primary and Standby badges.
- **Verification Points:** Roster version status transitions from `DRAFT` to `PUBLISHED`. Slots become immutable (`assigned_employee_id` locked).
- **Failure Conditions:** Publishing succeeds without notes, or allows re-publishing without generating a new version.
- **Cleanup Considerations:** Retain published roster for replacement workflow testing.

---

### Scenario RST-E2E-06: Shift Replacement Request & Strict Recusal Guard (FDR-03)
- **Scenario ID:** `RST-E2E-06`
- **Business Objective:** Verify that an assigned engineer can request a replacement, and that the requester is strictly forbidden from approving their own request.
- **Required Roles:** `MEMBER -> ADMIN`
- **Preconditions:** Alyx Vance is assigned Primary shift on `2027-03-15` in published roster.
- **Test Data:** Reason: 'Unplanned medical treatment', Urgency: 'NORMAL'.
- **Step-by-Step Browser Actions:**
  1. Log in as Alyx Vance (`QA_MEM_02`).
  2. Navigate to `/replacements/new`.
  3. Select assigned shift: `QA Spring Festival Support — 2027-03-15 (PRIMARY)`.
  4. Enter replacement reason and click 'Submit request'.
  5. Verify request created in PENDING status.
  6. Attempt to approve own request as Alyx Vance (verify button hidden/disabled).
  7. Log out and log in as Admin. Navigate to `/replacements/:id`.
- **Expected Results:**
  - *Step 1:* Alyx logged in; sees upcoming published shift.
  - *Step 2:* Create replacement form rendered.
  - *Step 3:* Shift selected.
  - *Step 4:* POST /api/v2/replacement-requests returns 201 Created.
  - *Step 5:* Request detail shows status PENDING; published shift remains unchanged.
  - *Step 6:* Self-approval is blocked in UI; direct API call returns HTTP 403 Forbidden.
  - *Step 7:* Admin views request detail with manager controls enabled.
- **Verification Points:** FDR-03 Recusal proven: Requester cannot approve their own replacement request under any circumstances.
- **Failure Conditions:** Self-approval succeeds (CRITICAL SECURITY BREACH) or published shift is deleted before approval.
- **Cleanup Considerations:** Keep request pending for manager approval.

---

### Scenario RST-E2E-07: Authorized Replacement Approval & Standby Vacancy Creation (FDR-07)
- **Scenario ID:** `RST-E2E-07`
- **Business Objective:** Verify authorized Team Lead approves the replacement by promoting Standby engineer, which automatically creates an unresolved standby vacancy.
- **Required Roles:** `TEAM_LEAD`
- **Preconditions:** Elena Vance holds `REPLACEMENT.APPROVE` authority grant; request is PENDING.
- **Test Data:** Approval Reason: 'Emergency medical coverage authorized'.
- **Step-by-Step Browser Actions:**
  1. Log in as Elena Vance (`QA_LEAD_01`).
  2. Navigate to `/replacements` and open request for Alyx Vance.
  3. Click 'Find candidates' button.
  4. Observe candidate recommendation list (Standby engineer prioritized).
  5. Select candidate and enter approval reason.
  6. Click 'Approve replacement' button.
  7. Navigate to `/standby`.
- **Expected Results:**
  - *Step 1:* Elena logged in; approver badge displayed.
  - *Step 2:* Request detail rendered with 'Find candidates' action.
  - *Step 3:* GET /candidates returns eligible available rotation candidates.
  - *Step 4:* Candidate selected.
  - *Step 5:* Reason populated.
  - *Step 6:* POST /api/v2/replacement-requests/:id/decide returns 200 OK.
  - *Step 7:* Standby dashboard displays 1 open vacancy created by promotion.
- **Verification Points:** Replacement request status = `APPROVED`. Primary shift reassigned to candidate. New open vacancy created in `standby_vacancy` with zero auto-refill.
- **Failure Conditions:** Request rejected without reason, or standby vacancy is automatically refilled without manager decision.
- **Cleanup Considerations:** Keep standby vacancy for manual resolution test.

---

### Scenario RST-E2E-08: Manager-Controlled Standby Vacancy Refill (No Auto-Fill)
- **Scenario ID:** `RST-E2E-08`
- **Business Objective:** Verify that open standby vacancies must be manually resolved by an authorized manager selecting an explicit replacement employee.
- **Required Roles:** `ADMIN`
- **Preconditions:** Open standby vacancy exists from Scenario E2E-07.
- **Test Data:** Candidate: Gordon Freeman, Reason: 'Manual squad balancing for standby depth'.
- **Step-by-Step Browser Actions:**
  1. Log in as Admin.
  2. Navigate to `/standby` and inspect 'Open Vacancies' table.
  3. Click 'Resolve vacancy' button on the open vacancy row.
  4. In the modal dialog, review eligible candidates.
  5. Select Gordon Freeman and enter mandatory resolution reason.
  6. Click 'Confirm resolution' button.
- **Expected Results:**
  - *Step 1:* Admin logged in.
  - *Step 2:* Table displays vacancy ID, source holiday, and status OPEN.
  - *Step 3:* Resolve modal opens with candidate dropdown.
  - *Step 4:* Candidates listed.
  - *Step 5:* Candidate selected and reason entered.
  - *Step 6:* POST /api/v2/standby-vacancies/:id/resolve returns 200 OK.
- **Verification Points:** Vacancy status transitions from `OPEN` to `RESOLVED`. Selected employee is assigned to the standby slot. Roster coverage restored.
- **Failure Conditions:** Vacancy resolved without employee selection, or auto-refill cascades silently.
- **Cleanup Considerations:** Retain resolved vacancy in history.

---

### Scenario RST-E2E-09: Shift Handover Documentation & Real-Time In-App Notifications
- **Scenario ID:** `RST-E2E-09`
- **Business Objective:** Verify engineers can document shift handover notes, and workflow events dispatch unread notifications to affected users.
- **Required Roles:** `MEMBER`
- **Preconditions:** Published assignments and replacement decisions completed.
- **Test Data:** Note Title: 'Handover - Ticket Ops Clean', Summary: 'All priority queues clear'.
- **Step-by-Step Browser Actions:**
  1. Log in as assigned engineer.
  2. Observe notification bell icon in top header; click bell icon.
  3. Verify unread notification regarding replacement approval.
  4. Click 'Mark as read' to dismiss notification badge.
  5. Navigate to `/handover` and click 'New shift note'.
  6. Select shift assignment, enter notes, and save.
  7. Inspect shift notes table.
- **Expected Results:**
  - *Step 1:* User logged in.
  - *Step 2:* Header badge shows unread count (e.g. '1').
  - *Step 3:* Notifications view opens listing shift change event.
  - *Step 4:* Badge count decrements to 0.
  - *Step 5:* Create handover note form rendered.
  - *Step 6:* POST /api/v2/handover-reports succeeds with 201.
  - *Step 7:* Note appears in table with timestamp and author name.
- **Verification Points:** Notifications correctly notify affected users. Handover report is immutable and linked to the specific assignment.
- **Failure Conditions:** Notification count does not decrement on read, or note creation fails.
- **Cleanup Considerations:** None.

---

### Scenario RST-E2E-10: Immutable Audit Ledger Inspection & Session Security Termination
- **Scenario ID:** `RST-E2E-10`
- **Business Objective:** Verify that every administrative mutation across Scenarios E2E-01 to E2E-09 was captured in the immutable audit ledger with correlation IDs.
- **Required Roles:** `ADMIN`
- **Preconditions:** Scenarios E2E-01 through E2E-09 executed.
- **Test Data:** Action filters: `EMPLOYEE_CREATED`, `ROSTER_PUBLISHED`, `REPLACEMENT_APPROVED`.
- **Step-by-Step Browser Actions:**
  1. Log in as Admin.
  2. Navigate to `/audit`.
  3. Inspect event log table: Timestamp, Actor, Action, Entity, Correlation ID.
  4. Filter by Action `ROSTER_PUBLISHED`.
  5. Click row to open details drawer; verify before/after JSON snapshot.
  6. Click user menu -> 'Sign out'.
  7. Attempt direct navigation back to `/audit`.
- **Expected Results:**
  - *Step 1:* Admin logged in.
  - *Step 2:* Audit log loads displaying comprehensive historical ledger.
  - *Step 3:* Filter narrows table to publication events.
  - *Step 4:* Drawer renders valid JSON payload with UUID correlation ID.
  - *Step 5:* Zero edit or delete buttons exist on audit records.
  - *Step 6:* POST /api/v2/session/logout executed; redirected to /login.
  - *Step 7:* Redirected to /login (session destroyed).
- **Verification Points:** Audit trail is complete, tamper-proof, and append-only. All operations possess correlation IDs. Sign out invalidates session completely.
- **Failure Conditions:** Audit entries missing for sensitive actions, or unauthorized access possible post-logout.
- **Cleanup Considerations:** Testing complete.

---
