# Holiday Support Roster — Assignment Engine Explained

**Algorithm Version:** `deterministic-branch-bound-1` (`POLICY_VERSION = 1`)
**Primary Code:** `SchedulingOrchestrator.java`, `RosterService.java`, `RecurringHolidayPolicy.java`

---

## 1. Simple Overview

Think of the assignment engine as a fair, deterministic scheduler that fills **Primary** and **Standby** support slots for every holiday in a roster period:

- First, it removes anyone who **cannot** work on that date (inactive employees, employees outside their employment or rotation dates, `ADMIN` and `MANAGER` accounts, employees with approved `UNAVAILABLE` declarations, and anyone already assigned to another slot on that same holiday).
- Next, it chooses from the remaining eligible employees so that **Primary** slots are filled first, total coverage is maximized, and **no single employee accumulates disproportionately more historical Primary duties** than anyone else.
- If two choices are equally fair, it prefers keeping Primary pairs on the same holiday in the same team, then prefers employees who have gone the longest without a Primary duty, and finally breaks ties deterministically using a `SHA-256` hash of the inputs.

---

## 2. Execution Flow

```mermaid
flowchart TD
    A["Trigger: Holiday Change / Period Create / Reconcile"] --> B["SchedulingOrchestrator.reconcile / RosterService.reconcileExistingHolidays"]
    B --> C["syncRecurringHolidaysForPeriod (Sun, 2nd Sat, 4th Sat)"]
    C --> D["RosterService.generate (Lock period, load active holidays)"]
    D --> E["Candidate Discovery & validateEligibility (Active, Dates, Rotation, Not ADMIN/MANAGER)"]
    E --> F["Availability Filter (Exclude APPROVED/ACTIVE UNAVAILABLE)"]
    F --> G["Load Historical PRIMARY Credits & Last PRIMARY Dates"]
    G --> H["Allocator.solve (Bounded Branch-and-Bound: 25,000 nodes / 1,500 ms)"]
    H --> I["Apply Manual Overrides & Persist Assignment + AssignmentExplanation"]
    I --> J{"Unresolved Staffing Gaps?"}
    J -->|No| K["RosterService.publish (PUBLISHED version, snapshots, audit, outbox)"]
    J -->|Yes| L["GenerationRun = PARTIAL; Draft retained; Publication blocked"]
```

---

## 3. Class & Method Mapping (17 Stages)

| Stage | Class & Method | Input → Output / DB Effect | Rule Type |
|---|---|---|---|
| 1. Entry Point | `SchedulingOrchestrator.reconcile` | Auth + optional manual overrides → delegates to `RosterService.rerunAndPublishAfterHolidayChange` | Orchestration |
| 2. Input Validation | `RosterService.generate` | `periodId`, `idempotencyKey`, `requestedPolicy` → validates permission & policy `"1"` | Hard |
| 3. Holiday Selection | `RosterService.loadAssociatedActiveHolidays` | `RosterPeriod` → `ACTIVE` holidays ordered by `holiday_date ASC` | Hard |
| 4. Candidate Discovery | `RosterService.generate` (`employees.findByStatus(ACTIVE)`) | `ACTIVE` employees + `memberships.findEffectiveOn(date)` | Hard |
| 5. Eligibility Validation | `RosterService.validateEligibility` | Checks employment dates, `isRotationEligibleOn(date)`, `!isAdminEmployee`, `!isManagerEmployee` | **Hard** |
| 6. Availability Check | `RosterService.isUnavailable` (`availability.findEffectiveOn`) | Excludes `UNAVAILABLE` (`APPROVED`/`ACTIVE`) on `holidayDate` | **Hard** |
| 7. Conflict Check | `Allocator.usedByHoliday` & `manualUsedByHoliday` | Max 1 slot per employee per `holidayId` | **Hard** |
| 8. Fairness Calculation | `AssignmentRepository.effectivePrimaryCredits` & `lastEffectivePrimaryDates` | Counts distinct `PUBLISHED` `PRIMARY` duties per employee | Read-only input |
| 9–10. Primary & Standby Allocation | `RosterService.Allocator.search` | Orders slots `PRIMARY 1..P`, then `STANDBY 1..S` per holiday | Hard + Soft |
| 11. Team Preference | `Allocator.score()` (`sameTeamPairs`) | Counts same-holiday `PRIMARY` pairs sharing non-null `teamId` | **Soft** |
| 12. Deterministic Tie-Break | `Allocator.score()` (`stableTieBreak`) | Concatenated `sha256(fingerprint \| slot \| employeeCode)` | **Soft** |
| 13. Search Limits | `Allocator.search` (`25_000` nodes / `1_500 ms`) | Sets `OPTIMAL`, `FEASIBLE`, `TIME_LIMIT_REACHED`, `INFEASIBLE`, or `FAILED` | Guard |
| 14. Persistence | `RosterService.generate` + `persistAssignmentExplanations` | Saves `assignment`, `generation_run`, `staffing_gap`, `assignment_decision_explanation` | DB Write |
| 15. Reconciliation | `RosterService.reconcileExistingHolidays` | Syncs Sun/2nd/4th Sat, preserves complete valid holidays, fills missing slots | Transactional |
| 16. Manual Validation | `RosterService.generate` (`manualAssignments`) + `addDraftAssignment` | Re-runs `validateEligibility`, team scope, unavailability, conflict check | **Hard** |
| 17. Publication & Revisions | `RosterService.publish` & `createRevision` | Marks `PUBLISHED`, supersedes old version, queues `ROSTER_PUBLISHED` outbox | Transactional |

---

## 4. Hard Eligibility Rules vs Soft Preferences

- **Hard Constraints (never violated, even for manual assignments or pins):**
  1. `Employee.status == ACTIVE` and `employmentStartDate <= date <= employmentEndDate`.
  2. `rotationEligibleFrom != null` and `rotationEligibleFrom <= date <= rotationEligibleTo`.
  3. Employee does **not** hold an active `ADMIN` or `MANAGER` role on `date`.
  4. Employee has no effective `UNAVAILABLE` record on `date`.
  5. Employee is not already assigned to another slot on the same `holidayId`.
- **Soft Optimization Objectives (in strict lexicographic priority):**
  1. Maximize filled `PRIMARY` slots (`currentPrimaryAssigned`).
  2. Maximize total filled slots (`PRIMARY + STANDBY`).
  3. Minimize descending sorted `PRIMARY` credit vector (`fairness`: min-max workload equality; `STANDBY` slots do **not** add `PRIMARY` credits).
  4. Maximize `sameTeamPairs` among `PRIMARY` assignees on the same holiday.
  5. Maximize `recency` (days since last `PUBLISHED` `PRIMARY` duty; never-assigned = `Long.MAX_VALUE`).
  6. Minimize `stableTieBreak` (`SHA-256` ascending).

---

## 5. Bounded Search Limits & Honest Optimality

`Allocator` uses bounded branch-and-bound (`SEARCH_NODE_LIMIT = 25_000`, `SEARCH_TIME_LIMIT_MILLIS = 1_500L`) with lower-bound pruning on remaining `PRIMARY` slots, total slots, and `fairness` vector. Because search is bounded, large multi-month periods may terminate early with `FEASIBLE` or `TIME_LIMIT_REACHED` rather than proving global optimality; the engine explicitly records the exact `SearchStatus` and never falsely claims mathematical optimality when a limit is hit.

---

## 6. Worked Example (3 Holidays, 6 Employees)

**Setup:**
- **Holidays (1 Primary, 1 Standby each):** `H1` (`2027-01-03` Sun), `H2` (`2027-01-09` 2nd Sat), `H3` (`2027-01-10` Sun).
- **Employees:**
  - `E1` (`MEMBER`, Team A): `0` historical Primary credits, available all dates.
  - `E2` (`MEMBER`, Team A): `1` historical Primary credit, available all dates.
  - `E3` (`TEAM_LEAD`, Team B): `0` historical Primary credits, **UNAVAILABLE** on `H1` (`2027-01-03`).
  - `E4` (`MEMBER`, Team B): `2` historical Primary credits, available all dates.
  - `E5` (`ADMIN`, Team A): `0` credits → **excluded** by `isAdminEmployee`.
  - `E6` (`MEMBER`, Team A): `rotation_eligible_from = 2027-02-01` → **excluded** by `isRotationEligibleOn`.

**Evaluation & Allocation (simplified single-slot view matching `Allocator` order):**
1. **Eligible pool:** `E5` and `E6` are filtered out before search. `E3` is excluded from `H1` slots only.
2. **H1 (`2027-01-03`) Primary:** Candidates `{E1(0), E2(1), E4(2)}`. `E1` has lowest projected credits (`0`), so `E1` is placed first (`E1` → `1` credit). **H1 Standby:** `{E2(1), E4(2)}` (`E1` excluded by `usedByHoliday`). `E2` has lower credits (`1` vs `2`) → `E2` assigned `STANDBY` (`E2` stays at `1` Primary credit).
3. **H2 (`2027-01-09`) Primary:** Candidates `{E3(0), E1(1), E2(1), E4(2)}`. `E3` has `0` credits → `E3` assigned `PRIMARY` (`E3` → `1` credit). **H2 Standby:** `E1(1)` or `E2(1)` selected over `E4(2)` (tie broken by `recency` then `SHA-256`).
4. **H3 (`2027-01-10`) Primary:** Candidates `{E1(1), E2(1), E3(1), E4(2)}`. Assigning `E2` keeps max Primary credits across `{E1, E2, E3, E4}` at `[2, 1, 1, 1]` instead of `[2, 2, 1, 0]` — minimizing the descending credit vector! **H3 Standby:** Remaining lowest-credit employee not used on `H3` (e.g. `E1` or `E3`).
5. **Result:** All 6 slots filled (`OPTIMAL` within node limit), `E5`/`E6` never assigned, `E3` respected on `H1`, and max workload balanced.

---

## 7. Important Classes Summary

- `SchedulingOrchestrator`: Single entry point for holiday-change reconciliation.
- `RosterService`: Period lifecycle, `syncRecurringHolidaysForPeriod`, `generate`, `Allocator`, `publish`, `reconcileExistingHolidays`, `getAssignmentExplanation`.
- `RecurringHolidayPolicy`: Office calendar (Sundays, 2nd & 4th Saturdays = holiday; 1st, 3rd, 5th Saturdays & Mon–Fri = working days).
- `AssignmentExplanation` & `AssignmentExplanationRepository`: Persists per-assignment selection reasons and competing candidate notes (`V31`).
