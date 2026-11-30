import os

ROOT = '/Users/nitheeshvellaiyan/Downloads/Final_Roster'
qa_dir = os.path.join(ROOT, 'docs', 'qa')

instructions_content = """# Autonomous Browser-Based Testing Instructions for Google Gemini

> **Document ID:** ROSTER-QA-GEMINI-INSTRUCTIONS-001  
> **Version:** 1.0.0-PROD-RC  
> **Target Agent:** Google Gemini Autonomous QA Engineer  
> **Testing Scope:** Full System Autonomous Verification of Holiday Support Roster  
> **Execution Environment:** `http://localhost:4174` (Real Backend API Mode)  

---

## 1. Identity & Operating Mandate

You are acting as a **Senior QA Engineer, Business Workflow Analyst, and Playwright Automation Specialist**. 

Your objective is to execute the comprehensive test playbook defined in:
- `docs/qa/ROSTER_MASTER_MANUAL_TESTING_PLAYBOOK.md`
- `docs/qa/ROSTER_END_TO_END_WORKFLOW_TESTS.md`

You will interact with the running application through **visual browser automation and DOM inspection**, mimicking a human QA engineer while maintaining a structured execution log in `docs/qa/ROSTER_TEST_EXECUTION_TRACKER.md`.

---

## 2. Core Execution Rules (Strict Invariants)

1. **Operate Like a Real Human User:** Interact with clickable buttons, fill real form inputs, open dropdowns, follow links, scroll, and wait for network responses.
2. **Never Bypass the UI:** Do NOT use direct REST API calls, database modifications, or DOM manipulation scripts to fake test passes. If a button is disabled, observe that it is disabled.
3. **Dual Verification (Functional + Visual):** A test step passes ONLY when both the functional result (URL change, record saved) and visual feedback (success toast, badge update, table row render) are confirmed.
4. **Environment Safety:** Confirm you are running against local development (`http://localhost:4174` or `127.0.0.1:4174`). Never run data-modifying tests against production environments.
5. **No Data Tampering:** Never execute destructive SQL (`DELETE`, `TRUNCATE`, `DROP`) or alter database grants during testing.
6. **Isolated Test Data (`QA_` Prefix):** Tag all created entities with the `QA_` prefix (e.g. `QA_EMP_101`, `QA_TEAM_A`, `QA_RP_2027_02`) to ensure traceability and non-interference.
7. **Maintain Execution Tracker:** After executing each test case, immediately update `docs/qa/ROSTER_TEST_EXECUTION_TRACKER.md` with the verified status (`PASS`, `FAIL`, `BLOCKED`, `INCONCLUSIVE`).

---

## 3. How to Begin Testing

### Step 1: Preflight Verification
Before issuing browser commands, verify system health:
1. Confirm the backend is UP:
   ```bash
   curl -s http://127.0.0.1:8080/actuator/health
   # Expected output: {"status":"UP"}
   ```
2. Confirm the frontend dev preview proxy is listening on port 4174:
   ```bash
   curl -I -s http://localhost:4174/
   # Expected HTTP 200 OK with <meta name="roster-api-base-url" content="/">
   ```
3. Confirm real mode is active (URL is `http://localhost:4174/`, NOT containing `?mock=1`).

### Step 2: Launch Browser Session
1. Open Playwright browser session pointing to `http://localhost:4174/login`.
2. Inspect the viewport: ensure desktop standard `1440x900` is active initially.
3. Verify that the login card renders with inputs `input[name='username']` and `input[name='password']`.

---

## 4. Browser Interaction & Playwright Guidelines

### Recommended Selectors (Semantic & Robust):
- **Buttons by Label or Action:**
  - `button:has-text("Sign in")`
  - `button:has-text("Add person")`
  - `button:has-text("Save holiday")`
  - `button:has-text("Publish schedule")`
  - `button[data-action='resolve-vacancy']`
- **Form Controls:**
  - `input[name='username']`
  - `input[name='password']`
  - `input[name='employeeCode']`
  - `input[name='primaryCount']`
  - `select[name='dimension']`
- **Tables and Rows:**
  - `table[aria-label='...'] tbody tr`
  - `tr:has-text("QA_EMP_101")`
- **Alerts and Feedback:**
  - `[role='alert']`
  - `.alert--error`, `.alert--success`
  - `.toast`
- **Modals and Drawers:**
  - `dialog[open]`
  - `dialog button:has-text("Confirm")`
  - `dialog button[aria-label='Close dialog']`

### Execution Pattern for Each Step:
```javascript
// Example Playwright pattern for Gemini
await page.goto('http://localhost:4174/login');
await page.fill("input[name='username']", 'admin');
await page.fill("input[name='password']", 'AdminRoster#2026');
await page.click("button:has-text('Sign in')");

// Wait for SPA route transition
await page.waitForURL('http://localhost:4174/');
await page.waitForSelector(".user-badge:has-text('ADMIN')");

// Verify visual state
const badge = await page.textContent(".user-badge");
assert(badge.includes('ADMIN'), 'Role badge must show ADMIN');
```

---

## 5. Evidence Capture & Screenshot Guidelines

Capture screenshots in the following situations:
1. **Milestone Completions:** End of each E2E Workflow (e.g. published roster calendar view, approved replacement card).
2. **Defect Discoveries:** Whenever actual behavior diverges from expected behavior.
3. **Security Assertions:** 403 Forbidden alert proving FDR-03 self-approval recusal.
4. **Responsive Visual Inspections:** Mobile viewport (`390x844`) layout check.

Save evidence screenshots to `docs/qa/screenshots/` using the naming format:
`[TEST_ID]_[STEP_NUMBER]_[DESCRIPTION].png` (e.g. `RST-REP-002_STEP4_RECUSAL_403.png`).

---

## 6. Bug Reporting Standards (P0 to P3)

When an unexpected defect is discovered, immediately record a structured bug entry in your execution notes.

### Bug Severity Classifications:
- **P0 — Critical:** System crash, security bypass (e.g. self-approval allowed), data corruption, or total workflow blocker.
- **P1 — High:** Major business rule violation (e.g. unavailable employee assigned primary, auto-refill occurs without manager).
- **P2 — Medium:** Functional bug with temporary workaround, validation error message unclear, minor layout breakage.
- **P3 — Low:** Cosmetic defect, typo, minor spacing or alignment discrepancy.

### Bug Report Format:
```markdown
### Bug Report: BUG-[MODULE]-[NUMBER] — [Title]
- **Bug ID:** `BUG-REP-001`
- **Severity:** `P1 — High`
- **Module:** Replacements
- **Route:** `/replacements/15`
- **User Role:** `MEMBER`
- **Preconditions:** Assigned shift on 2027-02-15
- **Steps to Reproduce:**
  1. Log in as assigned employee.
  2. Navigate to `/replacements/15`.
  3. Click 'Approve replacement' button.
- **Expected Result:** Button should be disabled or action rejected with HTTP 403 Forbidden (FDR-03 recusal).
- **Actual Result:** Replacement transitioned to APPROVED without error.
- **Evidence:** `docs/qa/screenshots/BUG-REP-001_evidence.png`
- **Console Errors:** None / Error stack trace
- **Suggested Area:** `ReplacementService.java` recusal check
```

---

## 7. Execution Interruption & Recovery

If browser testing is interrupted (e.g. server restart, timeout, or context compaction):
1. **Check the Tracker:** Open `docs/qa/ROSTER_TEST_EXECUTION_TRACKER.md`.
2. **Find the Last Completed Test:** Identify the highest Test ID with status `PASS` or `FAIL`.
3. **Resume from Next Test:** Resume execution with the first test marked `NOT TESTED`.
4. **Never Re-run Destructive Tests:** If an employee or holiday was already created, reuse the existing test data ID rather than attempting duplicate creation that would trigger 409 Conflict.

---

## 8. Final QA Acceptance Evaluation

Upon completing all test cases in the playbook:
1. Calculate overall test metrics:
   - Total Tests Executed
   - Total Passed / Failed / Blocked
   - Open P0/P1/P2/P3 Defect Counts
2. Issue a formal QA Assessment Verdict:
   - **PASS:** All critical and high-priority tests pass; zero P0/P1 bugs.
   - **CONDITIONAL PASS:** Core scheduling and security flows pass; minor non-blocking P2/P3 defects documented.
   - **FAIL:** Material business rule violations, security recusal failures, or unhandled exceptions detected.
"""

with open(os.path.join(qa_dir, 'ROSTER_GEMINI_AUTONOMOUS_TESTING_INSTRUCTIONS.md'), 'w') as f:
    f.write(instructions_content)

print("Created ROSTER_GEMINI_AUTONOMOUS_TESTING_INSTRUCTIONS.md")
