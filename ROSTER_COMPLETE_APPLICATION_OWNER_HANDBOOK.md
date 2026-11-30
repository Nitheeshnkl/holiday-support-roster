# ROSTER — COMPLETE APPLICATION UNDERSTANDING, USER GUIDE & OPERATIONS HANDBOOK

**Application:** Holiday Support Roster Management System (`Roster`)  
**Live Environment Inspected:** `http://localhost:4174`  
**Audience:** Project Owner, Non-Technical Operations Leads, and New System Operators  

---

## How to Read This Handbook (Accuracy & Evidence Labels)

Every statement in this handbook reflects what was inspected in the **live running application** at `http://localhost:4174` and cross-checked against the project's actual codebase and specifications. To keep everything 100% honest and transparent, you will see these labels throughout the guide:

- **VERIFIED IN APPLICATION** — Observed directly in the running browser UI and/or confirmed by safe interaction in the live app.
- **OBSERVED — NOT FUNCTIONALLY TESTED** — Seen on screen (for example, a button, field, or status badge), without clicking through a destructive or state-changing submission.
- **DOCUMENTED — NOT VERIFIED IN APPLICATION** — Implemented in the project's codebase or specifications, but currently blocked or not visible in the live browser session (for example, due to a permission gate or missing test data).
- **INFERRED** — Logical business explanation derived from visible labels and domain rules.

Where the running application behaves differently from its intended design, both **Expected behavior** and **Actual behavior** are explicitly noted.

---

## Table of Contents

- [Section 1 — Understanding Roster From Zero](#section-1--understanding-roster-from-zero)
- [Section 2 — All Users, Roles, and Permissions](#section-2--all-users-roles-and-permissions)
- [Section 3 — Complete Application Menu Guide](#section-3--complete-application-menu-guide)
- [Section 4 — Every Screen, Button, Field, and Action](#section-4--every-screen-button-field-and-action)
- [Section 5 — Complete Module Explanations](#section-5--complete-module-explanations)
- [Section 6 — What the System Does Automatically vs What Humans Must Do](#section-6--what-the-system-does-automatically-vs-what-humans-must-do)
- [Section 7 — Complete Roster Workflow: Step-by-Step User Guide](#section-7--complete-roster-workflow-step-by-step-user-guide)
- [Section 8 — Complete Glossary of Terms](#section-8--complete-glossary-of-terms)
- [Section 9 — Status Guide](#section-9--status-guide)
- [Section 10 — What Should I Do and When?](#section-10--what-should-i-do-and-when)
- [Section 11 — What Can Go Wrong?](#section-11--what-can-go-wrong)
- [Section 12 — Feature Reference Master Table](#section-12--feature-reference-master-table)
- [Section 13 — Button Reference Master Table](#section-13--button-reference-master-table)
- [Section 14 — Decision Guide](#section-14--decision-guide)
- [Section 15 — Security and Important Cautions](#section-15--security-and-important-cautions)
- [Section 16 — Screen-by-Screen Training](#section-16--screen-by-screen-training)
- [Section 17 — Visual Documentation](#section-17--visual-documentation)
- [Section 18 — If I Have 15 Minutes, How Do I Understand and Use Roster?](#section-18--if-i-have-15-minutes-how-do-i-understand-and-use-roster)
- [Section 19 — My Personal Owner's Cheat Sheet](#section-19--my-personal-owners-cheat-sheet)

---

# SECTION 1 — UNDERSTANDING ROSTER FROM ZERO

### 1.1 What is Roster?

**Roster** (full name: **Holiday Support Roster Management System**) is a web application that helps a company decide **who will work on public holidays**, track **who is available or unavailable**, publish an **official schedule**, handle **last-minute replacements** when someone cannot make it, keep **backup (Standby) staff** ready, record **shift handover notes**, and keep a **permanent history (audit log)** of every decision.

Instead of managing holiday shifts in spreadsheets, emails, or chat messages, Roster puts every holiday, person, availability declaration, shift assignment, and approval in one central system.

### 1.2 What problem does it solve?

Without Roster, managing holiday support typically causes seven major problems:

1. **Manual guesswork on holidays:** Someone has to manually look through spreadsheets to figure out who should work on Christmas, New Year's Day, or other holidays.
2. **Unfair workloads:** The same reliable people keep getting picked while others rarely work holidays, because nobody tracks historical holiday credits accurately.
3. **Scheduling unavailable people:** An employee who already said they are on leave gets accidentally scheduled because the spreadsheet wasn't updated.
4. **Confusion about who is actually on duty:** Multiple versions of a spreadsheet circulate, so staff and managers don't know which schedule is final.
5. **Chaotic last-minute replacements:** When someone falls sick or cannot work a published holiday shift, finding a replacement and getting manager approval happens informally over chat with no record.
6. **Silent backup gaps:** If a backup ("Standby") person steps up to cover a Primary shift, nobody notices that the Standby slot is now empty ("Standby vacancy").
7. **No proof of who decided what:** If a dispute or audit happens later, there is no tamper-evident log showing who generated a roster, who published it, or who approved a replacement.

### 1.3 How the entire system works

Roster follows a clear end-to-end lifecycle from setup to post-shift records:

```text
1. People, Teams & Authority Setup  -->  Add staff, group into teams, assign Team Leads, grant approval authority.
2. Holiday Setup                    -->  Define each holiday date and how many Primary & Standby people are needed.
3. Availability Declarations        -->  Employees (or Team Leads on their behalf) mark dates they are Available or Unavailable.
4. Roster Period Creation           -->  Create a planning window (e.g., December Holidays) covering target holidays.
5. Automatic Draft Generation       -->  The system's solver builds a fair Draft schedule respecting availability & fairness rules.
6. Draft Review & Manual Edits      -->  Authorized operators review the Draft and make manual adjustments if needed.
7. Official Publication             -->  An authorized publisher locks and publishes the schedule so everyone can see it.
8. Schedule Calendar & Notifications-->  Staff see their Primary/Standby duties on the Calendar and receive notifications.
9. Replacements & Manager Approval  -->  If someone cannot work a published shift, they submit a request; an authorized manager approves/rejects it.
10. Standby Activation & Vacancies  -->  If a Standby person covers a shift, a Standby Vacancy opens and must be manually filled.
11. Shift Notes (Handover)          -->  On-duty staff record operational notes, contacts, and action items for the next person.
12. Audit Log & Work History        -->  Every action is permanently recorded in the Audit Log and counted in Work History.
```

### 1.4 Real-world example

Imagine your company needs support coverage on **December 25 (Christmas Day)**:

1. **Administrator sets up the holiday (`Holidays`):** Creates "Christmas Day" on December 25, requiring **1 Primary** person (the main person on duty) and **1 Standby** person (the backup if the Primary person has an emergency).
2. **Employees submit availability (`My availability`):** Alyx, Gordon, and Priya open Roster. Priya marks December 24–26 as **Unavailable** (she is traveling). Alyx and Gordon mark themselves **Available**.
3. **Operator creates a Roster Period & Generates a Draft (`Schedules`):** The operator creates a period for December 2026 and clicks **Generate draft**. Roster automatically skips Priya (because she is Unavailable), checks who has worked fewer holidays in the past, and proposes **Alyx Vance** as **Primary #1** and **Gordon Freeman** as **Standby #1**.
4. **Publication (`Schedules` -> `Publish`):** The operator reviews the Draft, confirms all slots are filled, and clicks **Publish official roster**. Now the schedule is locked ("immutable") and visible on the **Schedule Calendar** to everyone.
5. **Last-minute change (`Requests`):** On December 23, Alyx gets sick and submits a **Replacement Request** ("Report unavailability"). Alyx cannot approve her own request.
6. **Manager review & Standby Vacancy (`Requests` & `Backup & Standby`):** A manager with **Approval Authority** reviews the request, sees eligible candidates, and approves promoting **Gordon Freeman** (or picking another eligible candidate). Because Gordon moved from Standby to Primary, Roster automatically creates an **open Standby Vacancy** so a manager knows they must manually assign a new Standby backup.
7. **Shift completion (`Shift Notes` & `Audit Log`):** After the shift, the on-duty engineer writes a **Handover Report** under **Shift Notes** summarizing what happened, and every single step—creation, generation, publication, replacement, and approval—is saved in the **Audit Log**.

---

# SECTION 2 — ALL USERS, ROLES, AND PERMISSIONS

In Roster, access is controlled in **two layers**:
1. **Roles** (`ADMIN`, `TEAM_LEAD`, `MEMBER`) — define what kind of user you are.
2. **Scopes & Special Grants** (`SCOPE:ORG`, `SCOPE:TEAM:<id>`, `SCOPE:OWN:<id>`, and **Approval Authority Grants** for `REPLACEMENT.APPROVE`) — define *whose* data you can see and whether you are allowed to approve replacement requests.

> **Important Live Observation (Verified in Application):**  
> In the running application right now, there is a mismatch between the backend and frontend scope format: the backend sends `SCOPE:ORG` and `SCOPE:OWN:1`, while the frontend checks for `ORG` and `OWN` without the `SCOPE:` prefix. Because of this bug, even an `ADMIN` user (`Mukesh`) currently sees **Access denied** on `/employees` (People & Teams), `/teams` (Teams), `/authority/grants` (Approval Authority), and `/duty-history` (Work History), and those items are hidden from the sidebar. The permissions below distinguish between what is **VERIFIED IN APPLICATION** and what is **DOCUMENTED — NOT VERIFIED IN APPLICATION**.

### Role 1: Administrator (`ADMIN`)

- **Who is this person?** The system owner or senior operations administrator responsible for setting up the company structure, holidays, schedules, and permissions.
- **Why does this role exist?** Someone needs full organization-wide visibility and setup control so the system can run smoothly.
- **What can this person do? (VERIFIED IN APPLICATION):** View Overview, Schedule Calendar, My availability, Schedules (create periods, generate drafts, view version history/revisions, publish), Holidays (create/view holidays), Requests (view and report unavailability), Backup & Standby (view standby assignments and record activations), Shift Notes (create/view handover reports), Audit Log (inspect system-wide audit events), Help Centre (view and create help articles), and Account & Security (change own password, sign out).
- **What is intended by design (DOCUMENTED — NOT VERIFIED IN APPLICATION due to the live scope bug):** Manage employees, teams, Team Leads, Approval Authority grants, and view organization-wide Work History.
- **What can this person NOT do?** An Administrator **cannot automatically approve replacement requests** unless they have also been explicitly given an **Approval Authority Grant** (`REPLACEMENT.APPROVE`), and **no user can ever approve a replacement request for themselves** (strict recusal rule).
- **What should this person normally do?** Configure holidays and staffing requirements, create roster periods, generate and review drafts, publish official rosters, monitor standby coverage, and inspect audit logs.
- **What should this person avoid doing?** Publishing a draft without checking staffing gaps, sharing their login credentials, or modifying holidays carelessly after schedules are published.
- **Example:** Mukesh signs in as `ADMIN` before December, configures Christmas Day (1 Primary, 1 Standby), generates the draft roster, reviews the fairness explanation, and publishes Version v1.

### Role 2: Team Lead (`TEAM_LEAD`)

- **Who is this person?** A supervisor or lead responsible for a specific team (assigned to a team via a Team Lead assignment).
- **Why does this role exist?** Team Leads need visibility into their own team's availability, schedules, and duty history—and the ability to submit availability on behalf of a team member if needed—without having full company-wide admin control.
- **What can this person do? (DOCUMENTED — NOT VERIFIED IN APPLICATION):** View schedules and holidays, manage their own availability, manage availability on behalf of their team (`AVAILABILITY.MANAGE_ON_BEHALF` within `SCOPE:TEAM:<teamId>`), view team members, view team work history, report unavailability, create handover notes, and read notifications/help.
- **What can this person NOT do?** Cannot manage organization-wide settings, cannot appoint other Team Leads (`ADMIN`-only), cannot grant Approval Authority, cannot view Audit Logs (`AUDIT.READ` is Admin-only), and cannot approve replacements unless separately granted Approval Authority.
- **What should this person normally do?** Ensure their team members submit availability on time, submit availability on behalf of an employee who is away/unable to access the system, and monitor team handover notes.
- **What should this person avoid doing?** Submitting availability on behalf of someone without confirming with them first.

### Role 3: Member (`MEMBER`)

- **Who is this person?** A regular support engineer or staff member who works holiday shifts.
- **Why does this role exist?** Staff members need a simple, self-service view of their own shifts, holidays, availability, replacement requests, and handover notes—without seeing sensitive admin controls or other people's private HR/audit records.
- **What can this person do? (DOCUMENTED — NOT VERIFIED IN APPLICATION):** View Overview, view Schedule Calendar, submit their own availability (`AVAILABILITY.MANAGE_OWN`), view holidays and published rosters, request a replacement for their own published assignment (`REPLACEMENT.REQUEST_OWN`), view/create Shift Notes (`HANDOVER.READ`, `HANDOVER.CREATE`), read their own Work History, and read Help articles & Notifications.
- **What can this person NOT do?** Cannot create or edit employees, teams, or holidays; cannot generate or publish rosters; cannot approve replacements; cannot view Audit Logs.
- **What should this person normally do?** Submit availability before deadlines, check the Schedule Calendar after publication, submit a replacement request immediately if an emergency prevents them from working, and write Shift Notes after completing duty.

### Special Capability: Replacement Approver (`REPLACEMENT.APPROVE` via Approval Authority Grant)

- **Who is this person?** Any authorized manager (can be an Admin, Team Lead, or designated manager) who has been explicitly granted **Approval Authority** either for the whole organization (`ORGANISATION`) or for a specific team (`TEAM`).
- **Why does this exist?** In Roster, **having the `ADMIN` role does not automatically let you approve replacements**. Approval power is separated and explicitly granted so organizations can enforce strict governance and dual control.
- **Strict Recusal Rule:** Even with Approval Authority, the system automatically blocks ("recuses") you from approving or rejecting a request if **you submitted the request**, **you are the assigned person being replaced**, or **you are one of the candidate replacements**.

### Role Permission Matrix

Legend: ✅ Allowed | ❌ Not allowed | 🔒 Restricted or conditional | 👁️ Read only

| Feature | Admin | Team Lead | Member | Approval Authority Holder | Verification Status |
|---|---|---|---|---|---|
| View employees (`/employees`) | 🔒 (Intended ✅, currently blocked by live scope bug) | 🔒 (Team scope) | 🔒 (Own scope) | — | **DOCUMENTED — NOT VERIFIED IN APPLICATION** |
| Create / Edit employees | 🔒 (Intended ✅, currently blocked by live scope bug) | ❌ | ❌ | — | **DOCUMENTED — NOT VERIFIED IN APPLICATION** |
| Create teams / Manage members | 🔒 (Intended ✅, currently blocked by live scope bug) | ❌ (Read team only) | ❌ | — | **DOCUMENTED — NOT VERIFIED IN APPLICATION** |
| Assign Team Lead | 🔒 (Intended ✅, currently blocked by live scope bug) | ❌ | ❌ | — | **DOCUMENTED — NOT VERIFIED IN APPLICATION** |
| Manage authority grants | 🔒 (Intended ✅, currently blocked by live scope bug) | ❌ | ❌ | — | **DOCUMENTED — NOT VERIFIED IN APPLICATION** |
| View holidays (`/holidays`) | ✅ | 👁️ | 👁️ | — | **VERIFIED IN APPLICATION** (Admin) / **DOCUMENTED** (others) |
| Create / Edit holidays | ✅ | ❌ | ❌ | — | **VERIFIED IN APPLICATION** (Admin) |
| Submit own availability | ✅ | ✅ | ✅ | — | **VERIFIED IN APPLICATION** (Admin) |
| Submit availability for others | ✅ | 🔒 (Team scope) | ❌ | — | **DOCUMENTED — NOT VERIFIED IN APPLICATION** |
| Create roster period / Generate draft | ✅ | ❌ | ❌ | — | **VERIFIED IN APPLICATION** (Admin) |
| Review draft / Version history | ✅ | 👁️ (Published) | 👁️ (Published) | — | **VERIFIED IN APPLICATION** (Admin) |
| Edit draft assignments manually | ✅ | ❌ | ❌ | — | **OBSERVED — NOT FUNCTIONALLY TESTED** |
| Publish roster | ✅ | ❌ | ❌ | — | **OBSERVED — NOT FUNCTIONALLY TESTED** |
| Request replacement (own shift) | ✅ | ✅ | ✅ | — | **VERIFIED IN APPLICATION** (Admin) |
| Approve / Reject replacement | ❌ (Unless granted) | ❌ (Unless granted) | ❌ (Unless granted) | 🔒 (Must not be recused) | **DOCUMENTED — NOT VERIFIED IN APPLICATION** |
| Activate standby / Resolve vacancy | ✅ (`STANDBY.ACTIVATE`) | ❌ | ❌ | — | **VERIFIED IN APPLICATION** (Admin) |
| View Work History (`/duty-history`) | 🔒 (Intended ✅, currently blocked by live scope bug) | 🔒 (Team scope) | 🔒 (Own scope) | — | **DOCUMENTED — NOT VERIFIED IN APPLICATION** |
| View & Create Shift Notes (`/handover`) | ✅ | ✅ | ✅ | — | **VERIFIED IN APPLICATION** (Admin) |
| View Notifications (`/notifications`) | ✅ | ✅ | ✅ | — | **VERIFIED IN APPLICATION** (Admin) |
| View Help Centre (`/help`) | ✅ | ✅ | ✅ | — | **VERIFIED IN APPLICATION** |
| Create / Edit Help articles | ✅ | ❌ | ❌ | — | **VERIFIED IN APPLICATION** (Admin) |
| View Audit Log (`/audit`) | ✅ | ❌ | ❌ | — | **VERIFIED IN APPLICATION** (Admin) |

---

# SECTION 3 — COMPLETE APPLICATION MENU GUIDE

When signed in as `Mukesh` (`ADMIN`), the left sidebar displays three sections: **WORKSPACE**, **SCHEDULING**, and **TEAM & OPERATIONS**, plus top-bar utilities.

### 1. Overview (`/`) — *VERIFIED IN APPLICATION*
- **Where do I find it?** Sidebar → `WORKSPACE` → `Overview` (or click the **Roster** logo at top-left).
- **What is this page for?** Your home dashboard summarizing upcoming holidays, roster periods, pending replacement requests, and recent notifications.
- **Who should use it?** All signed-in users.
- **When should I open it?** At the start of your day or right after logging in to see what needs attention.
- **What can I do on this page?** Click **Refresh**, click **View calendar**, click **Open rosters**, click **View requests**, click **View all** (notifications), or click directly on any listed roster period (e.g., `Holiday Support 245938 (RP_245938)`).
- **What happens when I use it?** Navigates directly to the selected module or period detail.
- **What should I be careful about?** None — this is a safe read-only summary screen. *(Note: On the live screen, a stray `null` text currently appears below the hero banner.)*

### 2. Schedule Calendar (`/calendar`) — *VERIFIED IN APPLICATION*
- **Where do I find it?** Sidebar → `WORKSPACE` → `Schedule Calendar`.
- **What is this page for?** Visual calendar showing Primary duties, Standby backups, Holidays, Availability/Leave declarations, and Coverage gaps across Month, Week, Day, Agenda, and Team Grid views.
- **Who should use it?** All users with schedule or calendar read access.
- **When should I open it?** To check who is on duty on any holiday date, spot coverage gaps, or review team availability at a glance.
- **What can I do on this page?** Switch views (`Month`, `Week`, `Day`, `Agenda`, `Team Grid`), move between months (`<`, `Today`, `>`), jump to a date, filter by Roster Period / View State / Event Type, click **Set availability**, or click **Manage schedule**.
- **What happens when I use it?** Updates the calendar grid dynamically or navigates to availability/schedule management.
- **What should I be careful about?** Check the **Roster view state** dropdown (`Active (Published first)` vs Draft) so you don't mistake an unpublished Draft for the official schedule.

### 3. My availability (`/availability`) — *VERIFIED IN APPLICATION*
- **Where do I find it?** Sidebar → `WORKSPACE` → `My availability`.
- **What is this page for?** Declare dates when you are **Available** or **Unavailable** for holiday support, and view/manage existing declarations.
- **Who should use it?** All staff members (and Admins/Team Leads on behalf of staff).
- **When should I open it?** Before a roster period is generated, whenever your availability changes.
- **What can I do on this page?** Submit an availability/unavailability declaration, filter declarations by Employee ID or date range, click **Manage** on existing records, or click **Report published assignment unavailability**.
- **What happens when I use it?** Saves your declaration so the automatic roster solver respects it when generating future drafts.
- **What should I be careful about?** Submitting availability here **does not automatically cancel a shift that is already published** — if you already have a published shift, use **Report published assignment unavailability** instead.

### 4. Schedules (`/roster`) — *VERIFIED IN APPLICATION*
- **Where do I find it?** Sidebar → `SCHEDULING` → `Schedules`.
- **What is this page for?** Manage Roster Periods (planning windows), inspect versions, generate automated drafts, review fairness explanations, create reasoned revisions, and publish official schedules.
- **Who should use it?** Admins/roster operators (to create/generate/publish) and all users (to read published schedules).
- **When should I open it?** When planning a new holiday cycle, generating a draft, reviewing assignments, or publishing a schedule.
- **What can I do on this page?** View all roster periods, open a period's detail page (`/roster/:periodId`), generate drafts (`/generate`), filter slots (`/draft`), view version history & create reasoned revisions (`/history`), and publish (`/publish`).
- **What happens when I use it?** Clicking **Generate draft** runs the optimization engine to create a `DRAFT` version. Clicking **Publish official roster** locks the version as `PUBLISHED`.
- **What should I be careful about?** **Publishing is permanent and locks the version.** Always verify every slot before publishing.

### 5. Holidays (`/holidays`) — *VERIFIED IN APPLICATION*
- **Where do I find it?** Sidebar → `SCHEDULING` → `Holidays`.
- **What is this page for?** View and configure official company holidays and specify how many **Primary** and **Standby** people are required for each holiday.
- **Who should use it?** Admins (to configure holidays) and all users (to view holidays).
- **When should I open it?** Before creating a roster period or whenever a new holiday is added.
- **What can I do on this page?** Filter by date range, switch between **List view** and **Month schedule**, and click **Configure holiday** (`/holidays/new`).
- **What happens when I use it?** Adds a holiday with explicit staffing counts (`Primary >= 1`, `Standby >= 0`) for the roster generator to fill.
- **What should I be careful about?** Changing holiday dates or staffing counts after a roster is published requires a **Roster Revision** rather than silent editing.

### 6. Requests (`/replacements`) — *VERIFIED IN APPLICATION*
- **Where do I find it?** Sidebar → `SCHEDULING` → `Requests`.
- **What is this page for?** Report unavailability for an already-published shift (creating a Replacement Request) and review/filter replacement requests by status.
- **Who should use it?** All users (to report unavailability for their shift) and authorized Approval Authority holders (to approve/reject requests).
- **When should I open it?** As soon as someone assigned to a published shift cannot work.
- **What can I do on this page?** Filter by `Request status`, click **Report unavailability** (`/replacements/new`), and open request details.
- **What happens when I use it?** Submits a replacement request, checks for eligible candidates, and notifies authorized approvers (or flags `UNRESOLVED_STAFFING_GAP` if no candidate is eligible).
- **What should I be careful about?** You cannot approve your own replacement request.

### 7. Backup & Standby (`/standby`) — *VERIFIED IN APPLICATION*
- **Where do I find it?** Sidebar → `SCHEDULING` → `Backup & Standby`.
- **What is this page for?** View all Standby (backup) assignments and record **Standby Activations** when a Standby person is called in to cover a Primary shift.
- **Who should use it?** Admins / authorized operators with `STANDBY.ACTIVATE` permission, and readers with `ROSTER.READ`.
- **When should I open it?** When an emergency happens and a Standby person is activated to take over a Primary shift, or to check who is on Standby.
- **What can I do on this page?** Filter by `Holiday from` / `Holiday to`, click **Use for activation** on a Standby row to prefill the form, and submit **Record standby activation**.
- **What happens when I use it?** Records the activation permanently against both the Standby assignment ID and Primary assignment ID.
- **What should I be careful about?** Make sure you select the exact matching Primary assignment ID and enter a clear activation reason.

### 8. Shift Notes (`/handover`) — *VERIFIED IN APPLICATION*
- **Where do I find it?** Sidebar → `TEAM & OPERATIONS` → `Shift Notes`.
- **What is this page for?** Create and read **Operational Handover Reports** (shift summaries, notes, contacts, references, and action-required items) tied to a specific assignment.
- **Who should use it?** Engineers completing or starting a holiday shift, Team Leads, and Admins.
- **When should I open it?** At the end of a shift (to leave handover notes) or before starting a shift (to read what happened previously).
- **What can I do on this page?** Create a handover report with multiple structured items (`NOTE`, `CONTACT`, `REFERENCE`, `ACTION_REQUIRED`), or filter existing reports by `Assignment ID`.
- **What happens when I use it?** Saves the handover report so incoming staff and managers have full operational context.
- **What should I be careful about?** Always enter the correct `Assignment ID`. Use `Supersedes handover report ID` only when writing an addendum/correction to an earlier report.

### 9. Audit Log (`/audit`) — *VERIFIED IN APPLICATION*
- **Where do I find it?** Sidebar → `TEAM & OPERATIONS` → `Audit Log`.
- **What is this page for?** Inspect the permanent, tamper-evident log of every important action taken in Roster (who did what, when, to which record, why, before/after state, and Correlation ID).
- **Who should use it?** Admins (`AUDIT.READ`).
- **When should I open it?** When investigating why a change happened, verifying who published a roster, or troubleshooting an issue.
- **What can I do on this page?** Filter by `From date` and `To date`, and paginate through events (`Previous`, `Next`).
- **What happens when I use it?** Displays read-only audit rows (25 per page).
- **What should I be careful about?** Audit records cannot be edited or deleted—they are permanent accountability records.

### 10. Help Centre (`/help`) — *VERIFIED IN APPLICATION*
- **Where do I find it?** Sidebar → `TEAM & OPERATIONS` → `Help Centre` (also accessible from the top-right account menu).
- **What is this page for?** Search and read role-based help articles, or (for Admins) create and publish new help articles.
- **Who should use it?** All users (reading) and Admins (`HELP.MANAGE` for creating/editing).
- **When should I open it?** When you need guidance on internal company procedures or how to use a workflow.
- **What can I do on this page?** Search by keyword, filter by `Category`, or click **Create help article** (`/help/manage/new`).

### 11. Top Bar Utilities — *VERIFIED IN APPLICATION*
- **Toggle navigation** (top-left hamburger icon): Collapses/expands the sidebar on smaller screens.
- **Jump ⌘K** (top-right): Quick-jump command palette (`Ctrl+K` / `⌘K`) to navigate rapidly to pages.
- **Notifications** (bell icon → `/notifications`): Shows unread notification badge and recent workflow alerts (roster publication, replacement requests, account events), with a **View all** link.
- **Account Menu** (`Mukesh User` dropdown): Links to **Account & Security** (`/account`), **Help Centre** (`/help`), and **Sign out**.

### 12. Hidden / Currently Blocked Routes (`People & Teams`, `Teams`, `Approval Authority`, `Work History`) — *DOCUMENTED — NOT VERIFIED IN APPLICATION*
- **Routes:** `/employees`, `/teams`, `/authority/grants`, `/duty-history`.
- **Expected behavior:** Visible under `TEAM & OPERATIONS` for `ADMIN` (and scoped views for `TEAM_LEAD` / `MEMBER`).
- **Actual behavior:** Currently hidden from the sidebar and show **Access denied** due to the `SCOPE:ORG` vs `ORG` prefix mismatch in `frontend/js/state/session-store.js`.

---

# SECTION 4 — EVERY SCREEN, BUTTON, FIELD, AND ACTION

### Screen 4.1 — Sign In (`/login`) — *VERIFIED IN APPLICATION*

- **Purpose:** Authenticates a user into Roster securely before granting access to any operational screen.
- **Who uses this screen?** Every user before starting a session.
- **How do I reach this screen?** Open `http://localhost:4174/login` (or automatically redirected here when not signed in).
- **Screen layout:** Centered card titled **Holiday Support Roster / Sign in**, subtitle *"Access your holiday support roster, availability, and requests."*, two input fields, a **Show** password toggle, primary **Sign in** button, and two links (**Forgot password?**, **Activate invited account**).

#### Buttons & Links
| Button / Action | What it means in simple language | When should I click it? | What happens after clicking? | Important caution |
|---|---|---|---|---|
| **Show / Hide** | Temporarily reveals or hides the typed password characters. | When you want to check for typos in your password. | Toggles password masking on/off. | Make sure nobody is looking over your shoulder. |
| **Sign in** | Submits your username/email and password to log in. | After entering both fields. | Verifies credentials and opens the **Overview** dashboard. | Repeated wrong attempts trigger temporary account/IP lockouts (`LoginThrottleService`). |
| **Forgot password?** | Opens the password reset request screen (`/forgot-password`). | If you forgot your password. | Navigates to `/forgot-password`. | Password reset requests are rate-limited to prevent abuse. |
| **Activate invited account** | Opens `/activate` for newly invited staff. | When you received an invitation link/token to activate your account for the first time. | Navigates to `/activate`. | Only for accounts in `PENDING` status. |

#### Fields
| Field name | What does it mean? | What should I enter/select? | Example | Is it mandatory? |
|---|---|---|---|---|
| **Username or work email \*** | Your login identifier. | Your Roster username or registered work email. | `Mukesh` | Yes (`*`) |
| **Password \*** | Your secret account password. | Your account password (minimum 12 characters). | *(your secret password)* | Yes (`*`) |

---

### Screen 4.2 — Overview (`/`) — *VERIFIED IN APPLICATION*

- **Purpose:** Gives a single-glance summary of upcoming holidays, roster periods, pending replacement requests, and recent notifications.
- **Who uses this screen?** All signed-in users.
- **How do I reach this screen?** Default landing page after login, or Sidebar → **Overview**.
- **Screen layout:** Dark blue hero banner (**Overview** + **Refresh** button), followed by four summary cards: **Upcoming holidays** (`View calendar`), **Roster periods** (`Open rosters`), **Pending replacement requests** (`View requests`), and **Recent notifications** (`View all`).

#### Buttons & Links
| Button / Action | What it means in simple language | When should I click it? | What happens after clicking? | Important caution |
|---|---|---|---|---|
| **Refresh** | Reloads the latest dashboard counts and lists from the server. | After another user makes changes or you want fresh data. | Re-fetches dashboard API data without reloading the browser tab. | Safe to click anytime. |
| **View calendar** | Shortcut to the Schedule Calendar. | To inspect holiday dates and assignments visually. | Navigates to `/calendar`. | None. |
| **Open rosters** | Shortcut to Schedules. | To manage or view all roster periods. | Navigates to `/roster`. | None. |
| **View requests** | Shortcut to Requests. | To review or submit replacement requests. | Navigates to `/replacements`. | None. |
| **View all** | Shortcut to Notifications. | To read all notifications. | Navigates to `/notifications`. | None. |
| *Roster Period link* (e.g. `Holiday Support 245938`) | Opens that specific roster period. | To inspect or work on that period's draft or published schedule. | Navigates to `/roster/:periodId`. | None. |

---

### Screen 4.3 — Schedule Calendar (`/calendar`) — *VERIFIED IN APPLICATION*

- **Purpose:** Visual calendar displaying who is assigned to Primary duty, who is Standby backup, which days are Holidays, who declared Availability/Leave, and any Coverage gaps.
- **Who uses this screen?** All users with `ROSTER.READ` or `CALENDAR.READ`.
- **How do I reach this screen?** Sidebar → **Schedule Calendar**.
- **Screen layout:** Header with **Set availability** and **Manage schedule** buttons; toolbar with `<`, `Today`, `>` navigation, current month (`December 2026`), date picker, view tabs (`Month`, `Week`, `Day`, `Agenda`, `Team Grid`), three filter dropdowns (Roster Period, View State, Event Type), and a 5-pill color legend (`Primary duty` blue, `Standby backup` gray, `Holiday` purple, `Availability / Leave` orange, `Coverage gap` red) above the calendar grid.

#### Buttons
| Button / Action | What it means in simple language | When should I click it? | What happens after clicking? | Important caution |
|---|---|---|---|---|
| **Set availability** | Shortcut to submit your availability. | When you want to mark dates Available or Unavailable. | Navigates to `/availability`. | Does not alter published shifts. |
| **Manage schedule** | Shortcut to Schedules. | When you want to generate, review, or publish a roster. | Navigates to `/roster`. | Only visible/useful for authorized operators. |
| **Previous period (`<`) / Today / Next period (`>`)** | Moves the calendar backward, to today's date, or forward. | When browsing other months/weeks. | Updates the displayed calendar dates. | None. |
| **Month / Week / Day / Agenda / Team Grid** | Changes how the calendar is laid out. | Use **Month** for overview, **Agenda** for a list, **Team Grid** for side-by-side comparison. | Switches the calendar layout immediately. | None. |

---

### Screen 4.4 — My availability (`/availability`) — *VERIFIED IN APPLICATION*

- **Purpose:** Lets staff declare dates they are Available or Unavailable and view/manage existing availability records.
- **Who uses this screen?** All users (`AVAILABILITY.MANAGE_OWN`, `AVAILABILITY.READ`, or `AVAILABILITY.MANAGE_ON_BEHALF`).
- **How do I reach this screen?** Sidebar → **My availability**.
- **Screen layout:** Header with **Report published assignment unavailability** button; **Submit availability or unavailability** form card; filter bar (`Employee ID (optional)`, `From date`, `To date`, **Filter**); and a table with columns: `Declaration`, `Date range`, `Employee ID`, `Reason code`, `Note`, `Record state`, `Actions` (**Manage**).

#### Buttons
| Button / Action | What it means in simple language | When should I click it? | What happens after clicking? | Important caution |
|---|---|---|---|---|
| **Report published assignment unavailability** | Opens the replacement request form (`/replacements/new`). | When you are **already assigned to a published shift** and cannot work. | Navigates to `/replacements/new`. | Do **not** just mark yourself Unavailable below if your shift is already published—use this button! |
| **Submit availability** | Saves your new availability or unavailability date range. | After filling in `Declaration type`, `Start date`, and `End date`. | Creates an `Active` availability record in the table and notifies the solver for future drafts. | Check dates carefully so you don't block yourself by mistake. |
| **Filter** | Filters the availability records table by Employee ID and date range. | When looking for specific dates or another employee's records (if permitted). | Reloads the table matching your filter. | None. |
| **Manage** | Opens the detail/management view for that availability record (`/availability/:id`). | To inspect or cancel an existing declaration. | Navigates to `/availability/:availabilityId`. | Cancelling an Active record removes it from future solver runs. |

#### Fields & Dropdowns
| Field name | What does it mean? | What should I enter/select? | Example | Is it mandatory? |
|---|---|---|---|---|
| **Declaration type \*** | Whether you can or cannot work. | Select `Unavailable` (cannot work) or `Available` (can work). | `Unavailable` | Yes (`*`) |
| **Reason code (optional)** | Short category tag for why you are unavailable. | Optional short reason label. | `ANNUAL_LEAVE` | No |
| **Start date \*** | First day of the declaration. | Date picker (`dd/mm/yyyy`). | `24/12/2026` | Yes (`*`) |
| **End date \*** | Last day of the declaration (inclusive). | Date picker (`dd/mm/yyyy`). | `26/12/2026` | Yes (`*`) |
| **Note (optional)** | Extra explanation for your manager/Team Lead. | Plain text note. | `Family travel` | No |

#### Status Indicators
| Status shown in app | Meaning | What happened | What should happen next? |
|---|---|---|---|
| **Active** | Currently valid declaration. | Record was submitted and is active. | The roster generator will respect it. |
| **Cancelled** | Withdrawn by user/operator. | Record was cancelled. | No longer affects future generation. |
| **Superseded** | Replaced by a newer overlapping record. | A newer declaration took precedence. | Check the newer `Active` record. |

---

### Screen 4.5 — Holidays (`/holidays` and `/holidays/new`) — *VERIFIED IN APPLICATION*

- **Purpose:** Lists configured public holidays and lets Admins define new holidays with required Primary and Standby headcounts.
- **Who uses this screen?** All users (read) and Admins (`CALENDAR.MANAGE` to configure).
- **How do I reach this screen?** Sidebar → **Holidays** (and **Configure holiday** → `/holidays/new`).
- **Screen layout:** Date filter (`From date`, `To date`, **Filter**), view tabs (`List view`, `Month schedule`), **Configure holiday** button, and either a table of holidays or an empty-state card (*"No holidays in this date range. Configure a holiday with explicit Primary (>=1) and Standby (>=0) counts before generating a roster."*).

#### Fields on Configure new holiday (`/holidays/new`)
| Field name | What does it mean? | What should I enter/select? | Example | Is it mandatory? |
|---|---|---|---|---|
| **Holiday name \*** | Human-readable name of the holiday. | Official holiday name. | `Christmas Day` | Yes (`*`) |
| **Holiday date \*** | Calendar date of the holiday. | Date picker. | `25/12/2026` | Yes (`*`) |
| **Primary count \*** | Number of main on-duty support staff needed. | Whole number `>= 1`. | `1` | Yes (`*`) |
| **Standby count \*** | Number of backup staff needed. | Whole number `>= 0`. | `1` | Yes (`*`) |
| **Duty window start (UTC)** | Optional start time of the support shift in UTC. | Time/timestamp if shift isn't standard all-day. | `00:00` | No |
| **Duty window end (UTC)** | Optional end time of the support shift in UTC. | Time/timestamp if shift isn't standard all-day. | `23:59` | No |

---

### Screen 4.6 — Schedules & Roster Detail (`/roster`, `/roster/:id`, `/generate`, `/draft`, `/history`, `/assign`, `/publish`) — *VERIFIED IN APPLICATION*

- **Purpose:** The heart of Roster. Lets operators manage Roster Periods, run the automatic draft generator, inspect fairness explanations, review or filter slots, create reasoned revisions, and publish official schedules.
- **Who uses this screen?** Admins/operators (`ROSTER.GENERATE`, `ROSTER.MANUAL_ASSIGN`, `ROSTER.REVISE`, `ROSTER.PUBLISH`) and all readers (`ROSTER.READ`).
- **How do I reach this screen?** Sidebar → **Schedules** → click a period (e.g., `Holiday Support 245938 (RP_245938)`).

#### Sub-screen Actions & Buttons
| Button / Action | Where | What it means in simple language | What happens after clicking? | Important caution |
|---|---|---|---|---|
| **Generate draft** | `/roster/:id` | Opens `/roster/:id/generate` to run the auto-scheduler. | Navigates to the Generation parameters screen. | Generates a **Draft**—does not publish automatically. |
| **Generate draft roster** | `/roster/:id/generate` | Runs the deterministic branch-and-bound solver. | Evaluates all employees' availability & fairness credits and creates a `DRAFT` version + `GenerationRun` record. | Requires `Algorithm version` and `Policy version` inputs. |
| **Versions & revisions** | `/roster/:id` | Opens `/roster/:id/history`. | Shows all versions (`Draft`, `Reviewed`, `Published`, `Superseded`) and the reasoned revision form. | Use reasoned revisions to correct published schedules. |
| **Add change item** | `/roster/:id/history` | Adds another change row to a reasoned revision. | Appends fields for `Holiday`, `Change type`, `Employee ID`, `Slot type`, `Slot number`. | Only use for deliberate post-publication corrections. |
| **Create reasoned draft revision** | `/roster/:id/history` | Creates a new Draft version branched from a published version. | Creates a new Draft with your audit reason attached. | Still must be reviewed and published separately. |
| **Publish official roster** | `/roster/:id/versions/:vid/publish` | Locks and publishes a Draft/Reviewed version. | Marks the version `PUBLISHED` (immutable) and makes shifts official on the Calendar. | **STOP AND THINK:** Published versions cannot be casually edited! |
| **Handover** | `/roster/:id` (row action) | Opens Shift Notes for that assignment. | Navigates to `/handover` for that shift. | None. |

#### Dropdowns on Draft & History Views
- **Roster view state** (`/draft`): `Default / Active view`, `Published`, `Draft`, `Reviewed`.
- **Slot type** (`/draft`): `All slots (Primary & Standby)`, `Primary only`, `Standby only`.
- **Change type** (`/history` revision form):
  - `Assignment change` (`ASSIGNMENT`) — swap/assign a person in a slot.
  - `Holiday date change` (`DATE`) — adjust a holiday date.
  - `Staffing counts change` (`STAFFING`) — adjust Primary/Standby counts.
  - `Holiday cancellation` (`CANCELLATION`) — cancel a holiday in that version.

---

### Screen 4.7 — Requests (`/replacements` and `/replacements/new`) — *VERIFIED IN APPLICATION*

- **Purpose:** Lets an assigned employee report they cannot work a published shift, and lets authorized approvers review requests and candidate replacements.
- **Who uses this screen?** Assigned employees (to submit) and Approval Authority holders (to approve/reject).
- **How do I reach this screen?** Sidebar → **Requests**.
- **Dropdown (`Request status`):** `All statuses`, `Submitted`, `Awaiting Manager decision`, `Approved`, `Rejected`, `Unresolved staffing gap`, `Cancelled`.
- **Fields on `/replacements/new`:**
  - **Published assignment ID \*** — Numeric ID of the published shift you cannot work.
  - **Reason for unavailability \*** — Plain-English explanation of why you cannot cover the shift.
- **Buttons:** **Report unavailability**, **Filter**, **Submit unavailability request**, **Cancel**.

---

### Screen 4.8 — Backup & Standby (`/standby`) — *VERIFIED IN APPLICATION*

- **Purpose:** Lists Standby (backup) assignments and lets an operator record when a Standby engineer was activated to replace a Primary engineer.
- **Who uses this screen?** Operators with `STANDBY.ACTIVATE` and readers with `ROSTER.READ`.
- **How do I reach this screen?** Sidebar → **Backup & Standby**.
- **Table Columns:** `Assignment ID`, `Holiday`, `Standby person`, `Standby slot`, `Status`, `Actions` (**Use for activation**).
- **Form (`Record standby activation`):**
  - **Standby assignment ID \*** — Auto-filled when you click **Use for activation** on a row.
  - **Primary assignment ID \*** — The Primary shift ID that the Standby person covered.
  - **Activation reason \*** — Why the Standby person was called in.
- **Buttons:** **Use for activation**, **Record standby activation**, **Filter**.

---

### Screen 4.9 — Shift Notes (`/handover`) — *VERIFIED IN APPLICATION*

- **Purpose:** Creates and displays structured operational handover reports for holiday shifts.
- **Who uses this screen?** All staff with `HANDOVER.CREATE` / `HANDOVER.READ`.
- **How do I reach this screen?** Sidebar → **Shift Notes** (or **Handover** button on a roster row).
- **Fields:** `Assignment ID *`, `Supersedes handover report ID (for addendum only)`, `Operational summary *`, `Item type *` (`Note`, `Contact`, `Reference`, `Action required`), `Item title *`, `Details *`, plus `Filter by assignment ID (optional)`.
- **Buttons:** **Add handover item**, **Submit handover report**, **Filter**.

---

### Screen 4.10 — Audit Log (`/audit`), Notifications (`/notifications`), Help Centre (`/help`), Account & Security (`/account`) — *VERIFIED IN APPLICATION*

- **Audit Log (`/audit`):** Date filter (`From date`, `To date`, **Filter**), read-only table (`Timestamp`, `Actor`, `Action`, `Target`, `Reason`, `Before / After`, `Correlation ID`), and **Previous** / **Next** pagination.
- **Notifications (`/notifications`):** Displays workflow alerts (roster publication, replacement requests, account events).
- **Help Centre (`/help` & `/help/manage/new`):** Search box, `Category` dropdown (`All categories`, `Getting Started`), and **Create help article** form (`Title`, `Category`, `Publication status` [`Draft (admin-only)`, `Published (role-visible)`, `Retired`], `Summary`, `Visible role codes` checkboxes, `Content` with live safe text preview).
- **Account & Security (`/account`):** Shows signed-in session info, **Sign out** button, and **Change password** form (`Current password *`, `New password *`, `Confirm new password *`, each with a **Show** toggle).

---

# SECTION 5 — COMPLETE MODULE EXPLANATIONS

*(Each module summary below answers: What it is, Why it exists, Who uses it, Automatic vs Manual behavior, Dependencies, Downstream effects, and Mistake recovery.)*

1. **Authentication & Account Security (`/login`, `/account`, `/forgot-password`, `/activate`) — VERIFIED IN APPLICATION**
   - *What & Why:* Protects the system with password login, CSRF tokens, session timeouts, and brute-force throttling.
   - *Automatic vs Manual:* System automatically hashes passwords, enforces 12-char min / 72-byte max rules, throttles repeated bad logins (temporary lock after 10 failures), and expires old sessions. Humans manually enter credentials or change passwords.
   - *Mistake Recovery:* Use **Forgot password?** or wait out a temporary throttle lockout.

2. **Dashboard / Overview (`/`) — VERIFIED IN APPLICATION**
   - *What & Why:* Central landing page showing upcoming holidays, active roster periods, pending replacements, and recent notifications.
   - *Dependencies:* Pulls live data from Holidays, Schedules, Requests, and Notifications.

3. **Holidays (`/holidays`) — VERIFIED IN APPLICATION**
   - *What & Why:* Defines the official holiday dates and how many Primary & Standby slots each date requires.
   - *Dependencies & Effects:* **Must exist before** generating a roster; directly controls how many slots the solver creates.

4. **Availability (`/availability`) — VERIFIED IN APPLICATION**
   - *What & Why:* Records when staff are Available or Unavailable.
   - *Automatic vs Manual:* Humans submit date ranges; the solver automatically excludes `Unavailable` employees during draft generation. Overlapping records automatically mark older ones `Superseded`.

5. **Schedules / Roster Periods, Generation & Publication (`/roster`) — VERIFIED IN APPLICATION**
   - *What & Why:* Manages the full scheduling lifecycle from period creation → automatic Draft generation → review → immutable Publication → reasoned Revisions.
   - *Automatic vs Manual:* The solver automatically computes fair assignments (`deterministic-branch-bound`); humans must review and explicitly click **Publish official roster**.
   - *Mistake Recovery:* Before publication, regenerate or edit the draft. After publication, create a **Reasoned draft revision** under `Versions & revisions`.

6. **Schedule Calendar (`/calendar`) — VERIFIED IN APPLICATION**
   - *What & Why:* Visualizes Primary, Standby, Holidays, Availability, and Coverage gaps in one calendar.
   - *Automatic vs Manual:* Automatically reflects published rosters, drafts, holidays, and availability declarations.

7. **Requests / Replacements & Approval (`/replacements`) — VERIFIED IN APPLICATION**
   - *What & Why:* Handles post-publication shift changes cleanly with manager governance and recusal.
   - *Automatic vs Manual:* System automatically finds eligible candidates, checks recusal, flags `UNRESOLVED_STAFFING_GAP` if nobody is eligible, and—upon approval—promotes the replacement and opens a Standby Vacancy if a Standby moved to Primary. Humans submit the request and an authorized manager approves/rejects it.

8. **Backup & Standby (`/standby`) — VERIFIED IN APPLICATION**
   - *What & Why:* Tracks backup coverage and records real-world Standby activations.
   - *Automatic vs Manual:* Standby vacancies are created automatically when a Standby is promoted; resolving/filling a vacancy or recording an activation is strictly manual.

9. **Shift Notes / Handover (`/handover`) — VERIFIED IN APPLICATION**
   - *What & Why:* Preserves operational context across holiday shifts.
   - *Automatic vs Manual:* Humans write summaries and items (`Note`, `Contact`, `Reference`, `Action required`); system links them to the assignment ID.

10. **Notifications (`/notifications`) — VERIFIED IN APPLICATION**
    - *What & Why:* Alerts users to published schedules, replacement requests, staffing gaps, and account events.
    - *Automatic vs Manual:* Background worker polls the notification outbox automatically every 60 seconds and retries failed emails with backoff (`1, 5, 30, 120, 720` minutes).

11. **Audit Log (`/audit`) — VERIFIED IN APPLICATION**
    - *What & Why:* Tamper-evident compliance and troubleshooting trail.
    - *Automatic vs Manual:* 100% automatic—every state change writes an immutable row with timestamp, actor, action, target, reason, before/after state, and Correlation ID.

12. **Organization: People, Teams, Team Leads, Approval Authority & Work History — DOCUMENTED — NOT VERIFIED IN APPLICATION**
    - *What & Why:* Intended for managing employee profiles, team memberships, Team Lead appointments, `REPLACEMENT.APPROVE` authority grants, and historical duty credit reports.
    - *Current Status:* Blocked in the live UI by the `SCOPE:ORG` vs `ORG` frontend check bug.

---

# SECTION 6 — WHAT THE SYSTEM DOES AUTOMATICALLY VS WHAT HUMANS MUST DO

## A. Automatically Handled by Roster

| Automated Function | What Roster Does | When It Happens | What I Need to Do |
|---|---|---|---|
| **Fairness & Eligibility Calculation** *(VERIFIED IN APPLICATION)* | Runs the deterministic branch-and-bound solver: skips `Unavailable` staff, minimizes historical Primary shift credits, prefers same-team pairings, and breaks ties by recency. Standby shifts earn **0** primary credit. | When you click **Generate draft roster**. | Review the generated Draft and its **Feasibility summary**. |
| **Optimistic Locking (`If-Match` ETag)** *(DOCUMENTED)* | Checks version tags on updates/publishes and rejects stale overwrites with `409 Conflict`. | On every edit, revision, or publish action. | Refresh the page if you see a stale-version conflict. |
| **Idempotency Protection** *(DOCUMENTED)* | Prevents duplicate invitations, duplicate roster generations, or duplicate replacement submissions if a button is clicked twice. | On invite, generate, revise, and replacement requests. | Nothing—Wait for the single request to finish. |
| **Standby Vacancy Creation** *(DOCUMENTED)* | Automatically opens a `StandbyVacancy` (`OPEN`) when an approved replacement promotes a Standby person to Primary. | Immediately upon approving a replacement that promotes Standby. | Manually assign a new Standby person (auto-refill is prohibited). |
| **Staffing Gap Escalation** *(DOCUMENTED)* | Marks a replacement request `UNRESOLVED_STAFFING_GAP` and queues an alert if no eligible candidate exists. | When a replacement request is submitted with zero eligible candidates. | Manually intervene to find coverage. |
| **Notification Delivery & Retries** *(DOCUMENTED)* | Polls pending notifications and retries failed emails automatically (`1, 5, 30, 120, 720` min backoff). | Continuously in the background. | Check the Notifications bell. |
| **Login & Reset Throttling** *(DOCUMENTED)* | Tracks failed logins by account and IP, adding delays and temporary locks (default 15 minutes after 10 failures). | On repeated failed login or password-reset attempts. | Wait for the lockout window or contact an Admin. |
| **Immutable Audit Recording** *(VERIFIED IN APPLICATION)* | Logs actor, timestamp, action, target, reason, before/after state, and Correlation ID. | On every state-changing action. | Inspect `/audit` when reviewing history. |

## B. Actions That Require a Human

| Manual Action | Who Does It? | Why Can't/Shouldn't It Be Automatic? | When Must It Be Done? |
|---|---|---|---|
| **Configuring Holidays & Headcounts** | Admin | Business policy decides which dates are holidays and how many Primary/Standby staff are needed. | Before generating a roster. |
| **Submitting Availability** | Employee (or Team Lead on behalf) | Only humans know their personal leave, travel, or availability. | Before the draft generation deadline. |
| **Reviewing & Publishing a Draft** | Admin / Operator | Two-person / human sign-off ensures real-world sanity before locking an official schedule. | After draft generation, before the holiday cycle starts. |
| **Submitting a Replacement Request** | Assigned Employee | Only the employee knows if an unexpected illness or conflict prevents them from working. | As soon as a conflict arises on a published shift. |
| **Approving / Rejecting Replacements** | Approval Authority Holder | Requires human judgment and governance; strictly separate from the requester. | Promptly when a request is `Awaiting Manager decision`. |
| **Resolving Standby Vacancies** | Authorized Manager | Auto-refill is prohibited so managers consciously verify backup readiness. | Whenever a `StandbyVacancy` is `OPEN`. |
| **Writing Shift Handover Notes** | On-duty Engineer | Operational incidents, contacts, and next steps require human context. | At the end of each holiday shift. |

## C. Actions That Require Manager Approval

- **Replacement Requests (`REPLACEMENT.APPROVE`):**
  - *Who can approve?* Only a user with an active **Approval Authority Grant** (`ORGANISATION` scope or matching `TEAM` scope) who is **not recused** (cannot be the requester, the assigned employee, or a candidate).
  - *Before approval:* Status is `Submitted` or `Awaiting Manager decision`; the original published assignment remains active.
  - *After approval:* Status becomes `Approved`, the assignment is updated to the selected replacement, work history/credits adjust, and if a Standby was promoted, an `OPEN` Standby Vacancy is created.
  - *If rejected:* Status becomes `Rejected` and the original published assignment stays unchanged.

---

# SECTION 7 — COMPLETE ROSTER WORKFLOW: STEP-BY-STEP USER GUIDE

Think of this section as sitting beside you and walking through an entire holiday cycle from start to finish.

### Stage 1 — Initial Setup
1. **Sign in** at `http://localhost:4174/login` using your Administrator account (`Mukesh`).
2. Check **Overview** (`/`) to confirm the system is healthy and see any active Roster Periods.
3. *(Once-off setup)* Ensure organization timezone (`Asia/Kolkata` in `.env`), email/notification settings, and initial **Help Centre** articles are configured.

### Stage 2 — Employees and Teams
- **Intended workflow (DOCUMENTED — NOT VERIFIED IN APPLICATION):** Add employee profiles, group them into Teams, assign Team Memberships with valid dates, appoint Team Leads, and grant **Approval Authority** (`REPLACEMENT.APPROVE`) to designated managers.
- **Why it matters:** The scheduler needs active employees, and replacement requests need at least one unconflicted Approval Authority holder.
- **Live UI note:** Currently `/employees`, `/teams`, and `/authority/grants` show **Access denied** in the browser due to the `SCOPE:ORG` frontend check mismatch.

### Stage 3 — Holiday Setup
1. Go to **Holidays** (`/holidays`) → click **Configure holiday** (`/holidays/new`).
2. Enter the **Holiday name** (e.g., `New Year's Day`), **Holiday date**, **Primary count** (at least `1`—the main person working), and **Standby count** (`0` or more—the backup person on call).
3. Optionally enter **Duty window start/end (UTC)** if the shift has specific hours.
4. Click **Create holiday**.

### Stage 4 — Availability
1. Ask all team members to open **My availability** (`/availability`).
2. Each person chooses `Unavailable` (cannot work) or `Available` (can work), picks **Start date** and **End date**, optionally adds a **Reason code** and **Note**, and clicks **Submit availability**.
3. If someone does not submit availability, the solver treats them as eligible unless marked `Unavailable`.
4. Team Leads can submit availability on behalf of their team members (`AVAILABILITY.MANAGE_ON_BEHALF`, documented).

### Stage 5 — Roster Period
1. Go to **Schedules** (`/roster`).
2. A **Roster Period** is a named planning window (e.g., `Holiday Support 245938 (RP_245938)` for `Dec 25, 2026 – Dec 25, 2026`) that groups one or more holidays together.
3. Period statuses move from `OPEN` → `IN_REVIEW` → `PUBLISHED` → `CLOSED`.

### Stage 6 — Automatic Roster Generation
1. Open your Roster Period (`/roster/:periodId`) and click **Generate draft** (`/roster/:periodId/generate`).
2. Enter/confirm **Algorithm version** and **Policy version** and click **Generate draft roster**.
3. **What the system considers:** Every `ACTIVE` employee, their `Unavailable` dates, their historical **Primary shift credits** (fairness), **same-team pairing**, and **days since last duty**.
4. **If too few people are eligible:** The Generation Run reports a `PARTIAL` or `FAILED` feasibility summary so you know which slot could not be filled.

### Stage 7 — Draft Review
1. On `/roster/:periodId` or `/roster/:periodId/draft`, review every **Primary** and **Standby (backup)** assignment and read the **Generation runs and backend fairness explanations** table.
2. Remember: A **Draft** is private/provisional—employees are not officially scheduled until you publish.
3. If changes are needed before publishing, authorized operators can adjust assignments (`ROSTER.MANUAL_ASSIGN`) or re-run generation.

### Stage 8 — Publication
1. Open `/roster/:periodId/versions/:versionId/publish`.
2. Double-check all Primary and Standby slots.
3. Click **Publish official roster**.
4. **What changes:** The version turns `PUBLISHED` (immutable/locked), appears on the **Schedule Calendar**, and triggers publication notifications. Published assignments **cannot** be casually edited—future changes require a **Replacement Request** or a **Reasoned Revision**.

### Stage 9 — Calendar
1. Open **Schedule Calendar** (`/calendar`).
2. Use the legend colors: **Blue** = Primary duty, **Gray** = Standby backup, **Purple** = Holiday, **Orange** = Availability / Leave, **Red** = Coverage gap.
3. Switch between **Month**, **Week**, **Day**, **Agenda**, and **Team Grid** to verify coverage.

### Stage 10 — Replacement
1. If an employee cannot attend a **published** shift, they go to **Requests** (`/replacements`) → **Report unavailability** (`/replacements/new`) (or click **Report published assignment unavailability** on `/availability`).
2. They enter their **Published assignment ID** and **Reason for unavailability** and click **Submit unavailability request**.
3. The request enters `Submitted` / `Awaiting Manager decision`.
4. An authorized manager with **Approval Authority** (who is **not** the requester, assigned person, or a candidate) reviews eligible candidates and clicks **Approve** or **Reject**.
5. **Why can't the employee approve their own request?** To prevent self-approval and ensure fair operational oversight (strict recusal rule).

### Stage 11 — Standby Vacancy
1. If an approved replacement promotes the **Standby** person into the **Primary** slot, Roster automatically opens a **Standby Vacancy** (`OPEN`).
2. Because **auto-refill is prohibited**, a manager must manually review and resolve the vacancy so backup coverage is never silently missing.
3. For real-time emergencies on the day of the shift, operators open **Backup & Standby** (`/standby`), click **Use for activation**, enter the **Primary assignment ID** and **Activation reason**, and click **Record standby activation**.

### Stage 12 — Notifications
1. Click the **Notifications** bell in the top bar (or open `/notifications`) to see unread alerts for roster publication, replacement requests, staffing gaps, and account events.

### Stage 13 — Handover
1. Open **Shift Notes** (`/handover`)—or click **Handover** directly on a roster assignment row.
2. Enter the **Assignment ID**, write an **Operational summary**, add structured items (`Note`, `Contact`, `Reference`, `Action required`), and click **Submit handover report**.

### Stage 14 — Audit
1. Open **Audit Log** (`/audit`) to view the permanent record of every action: **Timestamp**, **Actor**, **Action**, **Target**, **Reason**, **Before / After**, and **Correlation ID**.
2. Filter by **From date** and **To date** to trace any event.

---

# SECTION 8 — COMPLETE GLOSSARY OF TERMS

### Roster
**Simple meaning:** A schedule showing who is working on which dates.  
**In Roster:** The name of this entire application and the official holiday support schedule it produces.  
**Example:** "Check the December Roster to see who is working Christmas."  
**Why should I care?** It is the single source of truth for holiday support duty.

### Roster Period
**Simple meaning:** A defined calendar window (start date to end date) for planning holidays.  
**In Roster:** A container (like `Holiday Support 245938 (RP_245938)`) that holds holidays, draft versions, and the published version.  
**Why should I care?** You must have a Roster Period before you can generate or publish a schedule.

### Draft
**Simple meaning:** A rough/provisional copy that is not final yet.  
**In Roster:** A generated schedule version (`DRAFT`) that operators can review and adjust before publishing.  
**Why should I care?** Drafts do not lock anyone into a shift until published.

### Published
**Simple meaning:** Official, final, and visible to everyone.  
**In Roster:** A locked (`PUBLISHED`) schedule version. It cannot be casually overwritten.  
**Why should I care?** Once published, changes require a formal Replacement Request or Reasoned Revision.

### Primary
**Simple meaning:** The main person responsible for working the holiday shift.  
**In Roster:** Slot type `PRIMARY`. Working a Primary shift earns historical duty credit used for fairness calculations.  
**Why should I care?** Every holiday must have at least 1 Primary slot (`Primary >= 1`).

### Standby
**Simple meaning:** The backup person on call in case the Primary person has an emergency.  
**In Roster:** Slot type `STANDBY` (displayed as `Standby (backup)`). Earns **0** primary fairness credit unless activated/promoted.  
**Why should I care?** Protects the company if the Primary person falls ill.

### Availability / Unavailable
**Simple meaning:** Whether a person is free (`Available`) or away/blocked (`Unavailable`) on given dates.  
**In Roster:** Declarations submitted on `/availability`. `Unavailable` blocks the automatic solver from assigning you.

### Candidate & Eligibility
**Simple meaning:** A person who qualifies to take a shift.  
**In Roster:** During generation or replacement, an employee who is `ACTIVE`, not marked `Unavailable`, and not already assigned to a conflicting slot.

### Fairness & Rotation
**Simple meaning:** Spreading holiday work evenly so the same people aren't overworked.  
**In Roster:** The solver minimizes **effective published primary shift credits**, favors team balance, and uses days-since-last-duty to rotate fairly.

### Assignment
**Simple meaning:** Assigning one specific person to one specific holiday slot (`Primary #1`, `Standby #1`, etc.).

### Replacement & Replacement Request
**Simple meaning:** Asking to swap out of a published shift because you can no longer attend.  
**In Roster:** Submitted on `/replacements/new`; requires manager approval.

### Approval & Authority Grant
**Simple meaning:** Formal permission from an authorized manager.  
**In Roster:** Replacement approval is **not** automatic for Admins—it requires an explicit **Approval Authority Grant** (`ORGANISATION` or `TEAM` scope).

### Team Lead & Membership
**Simple meaning:** A team's designated supervisor (`TEAM_LEAD`) and the list of people belonging to that team (`TeamMembership` with start/end dates).

### Scope
**Simple meaning:** How far a user's permission reaches—**Own** (only yourself), **Team** (your team), or **Organisation** (the whole company).

### Vacancy (Standby Vacancy) & Resolve
**Simple meaning:** An empty backup slot left behind when a Standby person moves up to cover Primary. "Resolve" means a manager manually assigns someone to fill that empty backup slot.

### Handover (Shift Notes)
**Simple meaning:** Notes left by the person finishing a shift for the person taking over (incidents, contacts, pending tasks).

### Audit & Immutable
**Simple meaning:** **Audit** is the permanent security diary of every action. **Immutable** means once written (like a Published roster or an Audit Log row), it **cannot be silently changed or deleted**.

### Snapshot & Version
**Simple meaning:** A **Version** (`v1`, `v2`) is a numbered edition of a schedule. A **Snapshot** freezes the exact holiday requirements at the time a schedule was created so later edits don't corrupt history.

### Concurrency & ETag
**Simple meaning:** **Concurrency** means two people trying to edit the same record at the same time. An **ETag** is a hidden version stamp Roster checks before saving so you don't accidentally overwrite someone else's newer change.

### Validation & Idempotency
**Simple meaning:** **Validation** checks that inputs make sense (e.g., `Primary >= 1`). **Idempotency** ensures clicking a button twice doesn't create two duplicate requests or two duplicate drafts.

### Correlation ID
**Simple meaning:** A unique tracking number attached to every action and error so support/developers can trace exactly what happened in the Audit Log or server logs.

### Status & Permission
**Simple meaning:** **Status** shows what stage a record is in (`Draft`, `Published`, `Approved`). **Permission** is a specific action a user is allowed to perform (`ROSTER.PUBLISH`, `AUDIT.READ`).

### Session, Notification, Backend, Frontend, API, Database
**Simple meaning:** Your **Session** keeps you logged in until you sign out or time out. **Notifications** are in-app/email alerts. The **Frontend** is the web screens you see; the **Backend** is the server brain enforcing rules; the **API** is how they talk; the **Database** (`holiday_roster_dev`) is where all records are permanently stored.

---

# SECTION 9 — STATUS GUIDE

### A. Roster Period & Version Statuses
| Status | Simple Meaning | What caused this status? | What happens next? |
|---|---|---|---|
| **OPEN** *(Period)* | Accepting holidays and drafts. | Period was created. | Generate a Draft. |
| **IN_REVIEW** *(Period)* | Draft is under review. | Draft generated / moved to review. | Publish or revise. |
| **PUBLISHED** *(Period / Version)* | Official, locked schedule. | Operator clicked **Publish official roster**. | Visible on Calendar; only changeable via Replacement or Reasoned Revision. |
| **CLOSED** *(Period)* | Past/archived cycle. | Period closed after completion. | Read-only history (revisions still possible if needed). |
| **DRAFT** *(Version)* | Provisional schedule. | **Generate draft** or **Create reasoned draft revision**. | Review and Publish. |
| **REVIEWED** *(Version)* | Checked and ready to publish. | Marked reviewed. | Publish. |
| **SUPERSEDED** *(Version)* | Replaced by a newer published version. | A newer revision was published. | Kept for history. |
| **CANCELLED** *(Version)* | Discarded draft. | Cancelled before publication. | No longer used. |

### B. Generation Run Statuses
| Status | Simple Meaning | What caused this status? | What happens next? |
|---|---|---|---|
| **RUNNING** | Solver is currently calculating. | **Generate draft roster** clicked. | Wait for completion. |
| **SUCCEEDED** | All Primary & Standby slots filled. | Solver found eligible people for every slot. | Review Draft and Publish. |
| **PARTIAL** | Some slots filled, some empty. | Not enough eligible/available staff. | Add availability or assign manually. |
| **FAILED** | Could not generate a valid draft. | Missing holidays or zero eligible staff. | Fix holidays/availability and retry. |

### C. Replacement Request & Standby Vacancy Statuses
| Status | Simple Meaning | What caused this status? | What happens next? |
|---|---|---|---|
| **SUBMITTED** | Request just created. | Employee submitted `/replacements/new`. | Moves to manager review. |
| **AWAITING_MANAGER_DECISION** | Waiting for an approver. | Eligible candidates exist; approver notified. | Authorized manager approves or rejects. |
| **APPROVED** | Replacement accepted. | Manager approved a candidate. | Assignment updates; if Standby promoted, opens a Standby Vacancy. |
| **REJECTED** | Request denied. | Manager rejected the request. | Original employee remains assigned. |
| **UNRESOLVED_STAFFING_GAP** | Urgent—nobody eligible! | No eligible/available candidate found. | Manager must manually arrange coverage. |
| **CANCELLED** | Request withdrawn. | Requester/operator cancelled it. | Original assignment remains. |
| **OPEN** *(Standby Vacancy)* | Backup slot is empty. | Standby person promoted to Primary. | Manager must manually resolve/fill. |
| **RESOLVED** *(Standby Vacancy)* | Backup slot refilled. | Manager assigned a new Standby. | Coverage restored. |

### D. Availability, Handover, Employee, Account & Notification Statuses
- **Availability:** `Active` (used by solver) → `Cancelled` (withdrawn) or `Superseded` (replaced by newer record).
- **Handover Report:** `Draft` → `Submitted` → `Archived`.
- **Employee / Team:** `Active` ↔ `Inactive`.
- **User Account:** `Pending` (invited) → `Active` (normal) → `Locked` (too many failed logins) or `Disabled` (turned off by Admin).
- **Notification Outbox:** `Pending` → `Processing` → `Delivered` (or `Retry` → `Failed`).

```text
Roster Version Lifecycle:   DRAFT  --->  REVIEWED  --->  PUBLISHED  --->  SUPERSEDED
                               \
                                `--->  CANCELLED

Replacement Lifecycle:      SUBMITTED  --->  AWAITING_MANAGER_DECISION  --->  APPROVED / REJECTED
                                \
                                 `--->  UNRESOLVED_STAFFING_GAP (if 0 eligible candidates)
```

---

# SECTION 10 — WHAT SHOULD I DO AND WHEN?

### Before each holiday roster cycle
- Verify upcoming holidays are created under **Holidays** with accurate **Primary** and **Standby** counts.
- Remind staff to submit their **Available / Unavailable** dates under **My availability**.
- Ensure at least one manager has active **Approval Authority**.

### When a new employee joins / leaves / Team Lead changes
- **Joins:** *(Intended in People & Teams)* Create employee profile, send account invite, add to Team Membership, assign `MEMBER` (or `TEAM_LEAD`) role.
- **Leaves:** Set employee/account status to `INACTIVE`/`DISABLED`, end Team Membership, and submit replacements for any future published shifts.
- **Team Lead changes:** Update Team Lead assignment so team scope transfers cleanly.

### When a holiday is added or changed
- Before publishing: edit/add under **Holidays** and regenerate the Draft.
- After publishing: go to **Schedules** → **Versions & revisions** and create a **Reasoned draft revision** (`Holiday date change`, `Staffing counts change`, or `Holiday cancellation`).

### Before generating a roster
- Confirm every holiday in the period has `Primary >= 1`.
- Confirm employees have submitted their unavailability.

### Before publishing
- Verify **Run Status** is `SUCCEEDED` (no unfilled slots).
- Review **Generation runs and backend fairness explanations**.
- Confirm no obvious conflicts on **Schedule Calendar**.

### When an employee requests a replacement / Standby vacancy opens
- **Replacement:** Open **Requests**, check the reason, review eligible candidates, ensure you are not recused, and **Approve** or **Reject**.
- **Standby Vacancy:** Open **Backup & Standby**, identify an eligible backup, and resolve the open vacancy manually.

### After a roster is published
- Confirm notifications were queued, check **Schedule Calendar** (`Active (Published first)`), and remind on-duty staff to record **Shift Notes** after their shift.

---

# SECTION 11 — WHAT CAN GO WRONG?

| Problem | What it means | Why it may happen | What I should do |
|---|---|---|---|
| **I cannot log in** | Authentication rejected or blocked. | Wrong username/password, `PENDING`/`DISABLED` account, or temporary lockout after 10 wrong attempts. | Check spelling with **Show**, wait 15 minutes if throttled, or use **Forgot password?**. |
| **I cannot see People & Teams / Approval Authority / Work History** | Menus are hidden or show **Access denied**. | *(Known Live Bug)* Backend sends `SCOPE:ORG` while frontend checks `ORG`. | Report to engineering to align scope prefix; use backend/API or wait for fix. |
| **Roster generation fails or is `PARTIAL`** | Not all slots could be filled. | Too many staff marked `Unavailable`, or missing holidays in the period. | Check **Holidays** and **My availability**, then regenerate. |
| **Nobody is eligible for a replacement** | Request becomes `UNRESOLVED_STAFFING_GAP`. | Every other employee is `Unavailable` or already assigned. | Coordinate manually with staff to free someone up, then use a Reasoned Revision. |
| **I cannot approve a replacement** | Approve button hidden or rejected. | You lack an **Approval Authority Grant**, OR you are **recused** (requester, assigned person, or candidate). | Ask another non-recused manager with Approval Authority to review it. |
| **Save / Publish fails with `409 Conflict`** | Stale version (`If-Match` ETag mismatch). | Someone else updated the same record while you had it open. | Refresh the page, review the latest state, and try again. |
| **Page appears blank or stale** | Session expired or network hiccup. | Session exceeded maximum lifetime (`401 SESSION_EXPIRED`). | Refresh and sign back in at `/login`. |

---

# SECTION 12 — FEATURE REFERENCE MASTER TABLE

| Module | Feature | Who Can Use It? | What It Does | Automatic or Manual? | Approval Required? | Why It Exists |
|---|---|---|---|---|---|---|
| **Auth** | Sign In / Change Password | All users | Authenticates and secures sessions | Manual input / Auto throttling | No | Protects company data |
| **Overview** | Dashboard Cards | All users | Summarizes holidays, rosters, requests, alerts | Auto-refreshed | No | Quick situational awareness |
| **Calendar** | Month/Week/Day/Agenda/Grid | Readers (`ROSTER.READ`/`CALENDAR.READ`) | Visualizes shifts, backups, leaves, gaps | Auto-populated | No | Easy visual schedule check |
| **Availability** | Submit / Filter / Manage | Staff & Team Leads | Records `Available` / `Unavailable` dates | Manual entry / Auto-enforced by solver | No | Prevents scheduling staff on leave |
| **Holidays** | Configure Holiday | Admin (`CALENDAR.MANAGE`) | Sets holiday dates and Primary/Standby counts | Manual | No | Defines staffing targets |
| **Schedules** | Generate Draft | Admin (`ROSTER.GENERATE`) | Runs fairness & eligibility solver | **Automatic** calculation | No (Draft only) | Eliminates manual guesswork |
| **Schedules** | Publish Roster | Admin (`ROSTER.PUBLISH`) | Locks version as official & immutable | Manual trigger | Two-person review recommended | Establishes single source of truth |
| **Schedules** | Reasoned Revision | Admin (`ROSTER.REVISE`) | Creates audited draft revision from published | Manual | Separate Publish | Safe post-publication corrections |
| **Requests** | Report Unavailability | Assigned staff | Requests replacement for published shift | Manual / Auto candidate check | **Yes** (`REPLACEMENT.APPROVE`) | Handles emergencies cleanly |
| **Standby** | Record Standby Activation | Operators (`STANDBY.ACTIVATE`) | Logs backup stepping in for Primary | Manual | No | Tracks real-world backup usage |
| **Handover** | Shift Notes | Staff (`HANDOVER.CREATE`) | Records shift summary & action items | Manual | No | Smooth shift-to-shift continuity |
| **Audit** | Audit Log | Admin (`AUDIT.READ`) | Displays permanent action history | **Automatic** logging | No | Accountability & troubleshooting |
| **Help** | Help Centre | All (Read) / Admin (Manage) | Searchable role-filtered guides | Manual authoring | No | Self-service user guidance |

---

# SECTION 13 — BUTTON REFERENCE MASTER TABLE

| Button Name | Module / Page | Who Can Use It? | What Happens When Clicked? | Is the Action Reversible? | Important Notes |
|---|---|---|---|---|---|
| **Activate invited account** | `/login` | Invited users | Opens `/activate` | Yes (navigation) | For `PENDING` accounts |
| **Add change item** | `/roster/:id/history` | Admin | Adds another revision change row | Yes (before submit) | Part of reasoned revision |
| **Add handover item** | `/handover` | Staff | Adds another structured item (`Note`, `Contact`, etc.) | Yes (before submit) | — |
| **Back to holidays / roster** | Sub-pages | Authorized users | Returns to list/detail page | Yes | Discards unsaved form edits |
| **Cancel** | Forms | Form user | Closes form without saving | Yes | Safe exit |
| **Change password** | `/account` | Signed-in user | Updates your account password | Yes (change again) | Requires current password |
| **Configure holiday** | `/holidays` | Admin | Opens `/holidays/new` | Yes | — |
| **Create article** | `/help/manage/new` | Admin | Saves new Help Centre article | Yes (can edit/retire) | — |
| **Create help article** | `/help` | Admin | Opens `/help/manage/new` | Yes | — |
| **Create holiday** | `/holidays/new` | Admin | Saves new holiday & staffing counts | **UNKNOWN** (UI edit/delete not tested) | Double-check `Primary >= 1` |
| **Create reasoned draft revision** | `/roster/:id/history` | Admin | Creates new Draft from published version | Yes (Draft can be ignored/cancelled) | Requires written reason |
| **Filter** | Multiple tables | Signed-in user | Applies search/date/status filters | Yes | Read-only |
| **Forgot password?** | `/login` | Public | Opens `/forgot-password` | Yes | — |
| **Generate draft** | `/roster/:id` | Admin | Opens `/roster/:id/generate` | Yes | — |
| **Generate draft roster** | `/roster/:id/generate` | Admin | Runs solver & creates Draft version | Yes (Draft is not published) | Creates a `GenerationRun` |
| **Handover** | `/roster/:id` row | Staff | Opens Shift Notes for that shift | Yes | — |
| **Jump ⌘K** | Top bar | Signed-in user | Opens Quick Jump navigation | Yes | Keyboard shortcut `Ctrl+K` / `⌘K` |
| **Manage** | `/availability` row | Owner / Lead | Opens `/availability/:id` | Yes | — |
| **Manage schedule** | `/calendar` | Admin | Navigates to `/roster` | Yes | — |
| **Month / Week / Day / Agenda / Team Grid** | `/calendar` | Readers | Switches calendar view | Yes | Read-only |
| **Notifications** | Top bar | Signed-in user | Opens recent notifications popover | Yes | — |
| **Open rosters** | `/` (Overview) | Readers | Navigates to `/roster` | Yes | — |
| **Previous / Next** | `/audit`, `/calendar` | Readers | Moves page or calendar period | Yes | — |
| **Publish official roster** | `/roster/:id/versions/:vid/publish` | Admin | **Publishes & locks** the roster version | **No** (version becomes immutable; requires Revision to change) | **HIGH RISK — Review first!** |
| **Record standby activation** | `/standby` | Operator | Logs standby covering Primary shift | **No** (permanent operational & audit record) | Verify both IDs |
| **Refresh** | `/` (Overview) | Signed-in user | Reloads dashboard data | Yes | Safe |
| **Report published assignment unavailability** | `/availability` | Staff | Opens `/replacements/new` | Yes | Use for published shifts |
| **Report unavailability** | `/replacements` | Staff | Opens `/replacements/new` | Yes | — |
| **Return to Overview** | Access denied page | Signed-in user | Navigates to `/` | Yes | — |
| **Search** | `/help` | All users | Filters help articles | Yes | — |
| **Set availability** | `/calendar` | Staff | Navigates to `/availability` | Yes | — |
| **Show / Hide** | `/login`, `/account` | User | Toggles password visibility | Yes | — |
| **Sign in** | `/login` | Public | Authenticates user | Yes (can sign out) | Throttled on repeated failure |
| **Sign out** | Top bar / `/account` | Signed-in user | Ends session & returns to `/login` | Yes (sign back in) | — |
| **Submit availability** | `/availability` | Staff | Saves Active availability declaration | Yes (can cancel via Manage) | Affects future drafts only |
| **Submit handover report** | `/handover` | Staff | Saves operational handover report | **No** (creates permanent record; use Addendum to update) | Verify Assignment ID |
| **Submit unavailability request** | `/replacements/new` | Assigned staff | Creates Replacement Request | Yes (can be cancelled while pending) | Triggers approver notifications |
| **Use for activation** | `/standby` row | Operator | Prefills `Standby assignment ID` in form | Yes | Safe helper |
| **Versions & revisions** | `/roster/:id` | Admin | Opens `/roster/:id/history` | Yes | — |
| **View all / View calendar / View requests** | `/` (Overview) | Signed-in user | Navigates to module | Yes | — |

---

# SECTION 14 — DECISION GUIDE

Use these practical **If → Then** rules whenever you are unsure what to do:

- **When should I generate a roster?**  
  *If* all holidays for the period are configured (`Primary >= 1`) AND staff have submitted their availability → *then* go to **Schedules** → open the period → click **Generate draft**.
- **When should I edit a draft?**  
  *If* a generated `DRAFT` version has a valid reason for a human adjustment (e.g., last-minute local knowledge) before publication → *then* adjust it while it is still a `DRAFT`.
- **When should I publish?**  
  *If* the `GenerationRun` status is `SUCCEEDED`, every Primary and Standby slot is filled, and you have verified the Schedule Calendar → *then* click **Publish official roster**.
- **When should I approve a replacement?**  
  *If* you hold an active **Approval Authority Grant**, you are **not recused** (not the requester, assigned person, or candidate), AND you have confirmed the selected candidate is free and suitable → *then* approve the request.
- **When should I reject a replacement?**  
  *If* the request is invalid, unsubstantiated, or the proposed change cannot be accommodated safely → *then* reject the request (the original employee stays assigned).
- **When should I resolve a standby vacancy?**  
  *If* an approved replacement promoted a Standby engineer to Primary and left an `OPEN` Standby Vacancy → *then* manually assign a new Standby person so backup coverage is restored.
- **When should I create a handover?**  
  *If* you are finishing a holiday shift (or updating an earlier report via addendum) → *then* open **Shift Notes** (`/handover`), enter your `Assignment ID`, and submit the summary + action items.
- **When should I inspect the audit log?**  
  *If* you need to verify who published a version, who approved a replacement, or why a change occurred → *then* open **Audit Log** (`/audit`) and filter by date.

---

# SECTION 15 — SECURITY AND IMPORTANT CAUTIONS

- **Why users have different permissions:** A regular `MEMBER` shouldn't accidentally publish or alter company-wide schedules, and a `TEAM_LEAD` only needs visibility into their own team.
- **Why some buttons are hidden:** Roster hides buttons you don't have permission for (and the Backend enforces every rule independently, even if someone types a URL directly).
- **Why the requester cannot approve their own replacement:** Roster enforces a strict **recusal rule**—if you submitted the request, are the person being replaced, or are a candidate, you cannot approve it.
- **Why published schedules are protected:** Once published, everyone relies on that schedule. Protecting it from casual edits prevents silent surprises.
- **Why audit logs cannot be modified:** Permanent accountability requires that nobody—not even an Admin—can erase or rewrite history.
- **Why you should never share accounts:** Every action in the Audit Log records the signed-in user. Sharing an account destroys accountability.

### 🛑 STOP AND THINK BEFORE CLICKING

| High-Impact Action | What Happens If You Click It? | Before Clicking, Always Verify... |
|---|---|---|
| **Publish official roster** | Permanently locks the version (`PUBLISHED`), updates the Calendar, and sends notifications. Cannot be undone without a formal **Reasoned Revision**. | Run status is `SUCCEEDED` and all Primary/Standby slots are accurate. |
| **Record standby activation** | Permanently logs that a Standby person covered a Primary shift. | Both `Standby assignment ID` and `Primary assignment ID` match the real shift. |
| **Create reasoned draft revision** | Branches a new Draft from an official published version for post-publication changes. | Your written `Reason` clearly explains why the official schedule is changing. |
| **Submit unavailability request** | Initiates a formal Replacement workflow against a published shift. | You entered the exact `Published assignment ID`. |
| **Approve / Reject replacement** *(Authority holders)* | Changes an official published assignment and may open a Standby Vacancy. | You are not recused and the candidate is genuinely available. |

---

# SECTION 16 — SCREEN-BY-SCREEN TRAINING

1. **Start at Overview (`/`):** Look at the four cards (**Upcoming holidays**, **Roster periods**, **Pending replacement requests**, **Recent notifications**). Do not try to edit anything here—use the links to jump to the module you need. Next screen: **Holidays**.
2. **Holidays (`/holidays`):** Confirm your upcoming holiday exists with `Primary >= 1`. If missing, click **Configure holiday** and fill in Name, Date, Primary count, Standby count. Next screen: **My availability**.
3. **My availability (`/availability`):** Practice submitting an `Unavailable` date range (or `Available`). Notice how it appears as `Active` in the table below. Remember: use **Report published assignment unavailability** if a shift is already published. Next screen: **Schedules**.
4. **Schedules (`/roster` → `/roster/:id`):** Click a Roster Period (e.g., `Holiday Support 245938`). Read the green **Published official version** banner, inspect the **Roster slots and assignments** table (`Primary #1`, `Standby (backup) #1`), and check **Generation runs** (`Succeeded`). Next screen: **Schedule Calendar**.
5. **Schedule Calendar (`/calendar`):** Check the color legend (`Primary duty` blue, `Standby backup` gray, `Availability / Leave` orange) and switch between `Month`, `Week`, `Agenda`, and `Team Grid`.
6. **Requests (`/replacements`) & Backup & Standby (`/standby`):** Check for any pending requests or open standby activations.
7. **Shift Notes (`/handover`) & Audit Log (`/audit`):** Read or submit shift handover notes, and verify every action appears in the Audit Log with a Timestamp, Actor, and Correlation ID.

---

# SECTION 17 — VISUAL DOCUMENTATION

All screenshots below were captured directly from the live running application at `http://localhost:4174`.

### 1. Sign In Screen (`/login`)
![Sign In Screen](docs/handbook_screenshots/01-login.png)  
*Caption:* The **Sign in** screen at `/login`. Shows (1) **Username or work email** input, (2) **Password** input with **Show** toggle, (3) primary **Sign in** button, and (4) **Forgot password?** and **Activate invited account** links.

### 2. Overview Dashboard (`/`)
![Overview Dashboard](docs/handbook_screenshots/02-dashboard.png)  
*Caption:* The **Overview** dashboard after signing in as `Mukesh`. Shows the left sidebar (`WORKSPACE`, `SCHEDULING`, `TEAM & OPERATIONS`), top bar (`Jump ⌘K`, `Notifications`, `Mukesh User` menu), hero banner with **Refresh**, and the four summary cards. *(Note the stray `null` text currently rendered under the hero banner in the live app.)*

### 3. Schedule Calendar (`/calendar`)
![Schedule Calendar](docs/handbook_screenshots/03-calendar.png)  
*Caption:* The **Schedule Calendar** in `Month` view for December 2026. Shows **Set availability** and **Manage schedule** buttons, view tabs (`Month`, `Week`, `Day`, `Agenda`, `Team Grid`), three filter dropdowns, the 5-color legend, and Dec 25 assignments (`Alyx Vance` in blue Primary, `Gordon Freeman` in gray Standby, plus orange Availability markers).

### 4. My Availability (`/availability`)
![My Availability](docs/handbook_screenshots/04-availability.png)  
*Caption:* **My availability** showing the **Report published assignment unavailability** button at top-right, the **Submit availability or unavailability** form, filter bar, and the declarations table with `Manage` actions.

### 5. Holidays (`/holidays`)
![Holidays](docs/handbook_screenshots/05-holidays.png)  
*Caption:* **Holidays** screen showing the **Configure holiday** button, date filters, `List view` / `Month schedule` tabs, and the empty-state guidance when no holidays fall inside the filtered date range.

### 6. Schedules Detail (`/roster/1`)
![Schedules Detail](docs/handbook_screenshots/18-roster-detail.png)  
*Caption:* **Roster Period Detail** (`Holiday Support 245938 (RP_245938)`). Shows **Generate draft** and **Versions & revisions** buttons, view/slot/date filters, the green **Published official version v1** immutability notice, the **Roster slots and assignments** table (`Alyx Vance` Primary #1, `Gordon Freeman` Standby #1), and **Generation runs and backend fairness explanations** (`deterministic-branch-bound-1 / 1`, `Succeeded`).

### 7. Requests (`/replacements`) & Backup & Standby (`/standby`)
![Replacement Requests](docs/handbook_screenshots/10-replacements.png)  
![Backup and Standby](docs/handbook_screenshots/11-standby.png)  
*Captions:* Top: **Replacement requests** (`/replacements`) with `Request status` filter and **Report unavailability** button. Bottom: **Standby and activation** (`/standby`) showing standby rows with **Use for activation** buttons and the **Record standby activation** form.

### 8. Shift Notes (`/handover`) & Audit Log (`/audit`)
![Shift Notes](docs/handbook_screenshots/13-handover.png)  
![Audit Log](docs/handbook_screenshots/16-audit.png)  
*Captions:* Top: **Operational handovers** (`/handover`) with the **Create handover report** form and **Add handover item** button. Bottom: **Audit events** (`/audit`) showing date filters and the immutable audit table (`Timestamp`, `Actor`, `Action`, `Target`, `Reason`, `Before / After`, `Correlation ID`).

---

# SECTION 18 — "If I Have 15 Minutes, How Do I Understand and Use Roster?"

1. **What the system is for:** Roster schedules who works **Primary** (main) and **Standby** (backup) duty on company holidays fairly, handles last-minute **Replacements** with manager approval, and keeps a permanent **Audit Log**.
2. **Which roles exist:** **Admin** (system setup & scheduling), **Team Lead** (team visibility & on-behalf availability), **Member** (own availability, shifts, replacements, handovers), plus **Approval Authority Holders** (designated managers allowed to approve replacements).
3. **The basic lifecycle:** Configure Holidays → Staff submit Availability → Create Roster Period → **Generate draft** (automatic) → Review → **Publish official roster** (locks schedule) → Handle any Replacements/Standby → Write Shift Notes.
4. **The 5 most important modules:** **Holidays**, **My availability**, **Schedules**, **Schedule Calendar**, and **Requests**.
5. **The most important buttons:** **Configure holiday**, **Submit availability**, **Generate draft roster**, **Publish official roster**, and **Report unavailability**.
6. **Critical action requiring care:** **Publish official roster**—once published, the schedule is locked and visible to everyone.
7. **What Roster automates:** Fairness & eligibility calculation, availability enforcement, staffing-gap detection, standby vacancy creation, notifications, login throttling, and audit logging.
8. **What you must do yourself:** Set holiday headcounts, submit availability, review drafts, click Publish, approve replacements, resolve open Standby vacancies, and write Shift Notes.
9. **Where to look when something goes wrong:** Check **Audit Log** (`/audit`) for exact action history and Correlation IDs, and check **Generation runs** on `/roster/:id` for solver feasibility explanations.

---

# SECTION 19 — MY PERSONAL OWNER'S CHEAT SHEET

```text
================================================================================
                        ROSTER — OWNER'S ONE-PAGE CHEAT SHEET
================================================================================
WHO DOES WHAT:
  • Admin        : Holidays, Roster Periods, Generate Drafts, Publish, Audit Log
  • Team Lead    : Team schedule visibility, submit availability for team
  • Member       : Own availability, view calendar, request replacement, Shift Notes
  • Approver     : Holds Approval Authority Grant (cannot approve own request!)

MODULE MAP:
  • Setup Holidays        -> Holidays (/holidays)
  • Mark Leave/Available  -> My availability (/availability)
  • Build & Publish       -> Schedules (/roster)
  • Visual Check          -> Schedule Calendar (/calendar)
  • Swap Published Shift  -> Requests (/replacements)
  • Backup Activation     -> Backup & Standby (/standby)
  • End-of-Shift Summary  -> Shift Notes (/handover)
  • Accountability Trail  -> Audit Log (/audit)

AUTOMATIC vs MANUAL:
  • AUTOMATIC : Fairness math, excluding Unavailable staff, locking ETag checks,
                opening Standby Vacancies on promotion, Audit Log, Notifications.
  • MANUAL    : Holiday counts, Availability, Clicking Publish, Approving
                Replacements, Filling Standby Vacancies, Writing Shift Notes.

HIGH-RISK ACTIONS (STOP & CHECK FIRST):
  1. Publish official roster (locks schedule; changes need Replacement/Revision)
  2. Record standby activation (permanent operational record)
  3. Approve replacement (changes published duty; may open Standby Vacancy)

FULL WORKFLOW:
  Holidays -> Availability -> Period -> Generate Draft -> Review -> Publish
     -> Calendar & Alerts -> (If needed: Replacement -> Approval -> Standby)
     -> Shift Notes -> Audit Log
================================================================================
```
