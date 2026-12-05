# Holiday Support Roster — Assignment Engine Explained

**Audience:** Managers, Team Leads, Administrators, and Engineers  
**Algorithm Version:** `deterministic-branch-bound-1` (`POLICY_VERSION = 1`)

---

## 1. How a Holiday Becomes Part of a Roster Period

1. **Configured Holidays:** Holidays created via `/holidays/new` or CSV bulk import are stored in `holiday` with `status = ACTIVE`, `primary_count`, and `standby_count`.
2. **Recurring Weekends:** Under `RecurringHolidayPolicy`, every **Sunday**, **2nd Saturday**, and **4th Saturday** is a recurring non-working day.
   - When creating a Roster Period in `/roster`, **"Confirm holidays for this period"** automatically resolves both configured holidays and recurring weekend dates in `[startDate, endDate]`.
   - Overlapping dates are deduplicated so no duplicate `holiday` rows are created.
   - Confirmed dates are linked to the period in `roster_period_holiday`.
3. **Automatic Refresh on Holiday Changes:** Creating or editing a holiday triggers `SchedulingOrchestrator.reconcile`, which refreshes all non-`CLOSED` roster periods covering that date.

---

## 2. How Eligible Employees Are Identified

For every holiday date `D`, `RosterService` includes an employee only if **all** of the following hold:

1. **Active Employment:** `employee.status == ACTIVE`, `employment_start_date <= D` (or null), and `employment_end_date >= D` (or null).
2. **Rotation Eligibility:** `employee.rotation_eligible_from != null` and `D` falls within `[rotation_eligible_from, rotation_eligible_to]` (or open-ended).
3. **Non-Admin Policy:** Employees whose `user_account` holds an active `ADMIN` role assignment on date `D` are excluded from holiday support rotation.
4. **Approved Availability Check:** Employees with an `APPROVED` or `ACTIVE` `UNAVAILABLE` record in `availability_record` covering date `D` are excluded.
5. **Single-Slot-Per-Holiday Rule:** An employee cannot occupy more than one slot (neither two `PRIMARY` slots, two `STANDBY` slots, nor `PRIMARY + STANDBY`) on the same holiday.

*Note on Team Membership:* Active `team_membership` on date `D` is recorded on each candidate (`teamId`) to favor same-team pairing when multiple `PRIMARY` slots exist, rather than restricting cross-team coverage.

---

## 3. How `PRIMARY` and `STANDBY` Are Selected

The engine runs a **deterministic branch-and-bound search** (`RosterService.Allocator`, capped at `25,000` nodes / `1,500 ms`) across all slots (`PRIMARY 1..N`, then `STANDBY 1..M`) ordered by holiday date ascending. Candidate solutions are ranked strictly in this priority order:

1. **Maximize `PRIMARY` Coverage:** Fill as many `PRIMARY` slots as possible.
2. **Maximize Total Coverage:** Fill as many `PRIMARY + STANDBY` slots as possible.
3. **Fairness (Min-Max `PRIMARY` Credits):** Minimize the descending vector of total `PRIMARY` credits (`historical published PRIMARY credits + new PRIMARY credits in this run`) across all eligible employees. *`STANDBY` duties do not add `PRIMARY` credits.*
4. **Same-Team Pairing:** Maximize the number of `PRIMARY` pairs on the same holiday that share a non-null `teamId`.
5. **Recency:** Maximize the days since each selected employee's last published `PRIMARY` duty (employees with no prior `PRIMARY` duty receive highest recency priority).
6. **Deterministic Tie-Breaker:** Lexicographical comparison of `SHA-256(inputFingerprint + slot + employeeCode)` so identical inputs always produce the exact same roster.

---

## 4. How Existing Assignments Are Preserved & Reconciled

When **Reconcile Existing Holidays** (`POST /api/v2/roster-periods/{periodId}/reconcile`) runs on a non-`CLOSED` period:

1. Missing `roster_period_holiday` links for `ACTIVE` holidays in `[startDate, endDate]` are inserted (`INSERT IGNORE`).
2. For the latest `PUBLISHED` version of that period, any holiday whose existing `PRIMARY` and `STANDBY` assignees are all still eligible and available — and meet `primary_count` and `standby_count` — has its assignments **preserved verbatim**.
3. Only holidays with missing or invalidated slots are re-solved using the assignment engine.
4. If all slots are filled with zero staffing gaps, the new version is immediately **published** (`PUBLISHED`). If any staffing gap remains, the draft is saved (`INCOMPLETE_STAFFING_GAP`) and publication is blocked.

---

## 5. How Publication Works

- Publishing transitions the target `RosterVersion` to `PUBLISHED`, supersedes the previous `PUBLISHED` version, snapshots holiday names/dates in `roster_holiday_requirement_snapshot`, marks assignments `PUBLISHED`, writes an `AuditEvent`, and enqueues `ROSTER_PUBLISHED` notifications in `notification_outbox`.

---

## 6. How Managers Can Understand Why Someone Was Selected ("Why assigned?")

- Every assignment generated after Flyway `V31` persists an `assignment_decision_explanation` record (`GET /api/v2/assignments/{assignmentId}/explanation`) capturing:
  - Actual eligibility, availability, and conflict checks on that holiday date
  - Prior published `PRIMARY` credits and days since last `PRIMARY` duty
  - Eligible candidate pool size and whether the assignment was `AUTO` or `MANUAL`
  - Up to 8 competing eligible candidates and the exact reason they were not chosen for that slot
- In `/roster/:periodId`, clicking **"Why assigned?"** opens this decision record. Historical assignments created before `V31` accurately display: *"Explanation unavailable for this historical assignment"*.
