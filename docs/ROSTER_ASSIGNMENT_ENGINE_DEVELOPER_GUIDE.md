# Holiday Support Roster — Assignment Engine Developer Guide

**Primary Source Files:**
- `src/main/java/com/holidayroster/roster/application/SchedulingOrchestrator.java`
- `src/main/java/com/holidayroster/roster/application/RosterService.java` (`generate`, `Allocator`, `reconcileExistingHolidays`, `publish`, `getAssignmentExplanation`)
- `src/main/java/com/holidayroster/calendar/application/RecurringHolidayPolicy.java`
- `src/main/java/com/holidayroster/roster/domain/` (`RosterPeriod`, `RosterVersion`, `RosterSlot`, `GenerationRun`, `Assignment`, `AssignmentExplanation`)

---

## 1. Architecture & Execution Flow

`SchedulingOrchestrator` is the central entry point triggered after holiday creation, modification, CSV bulk import, and manual assignment. It delegates to `RosterService.rerunAndPublishAfterHolidayChange(...)`, ensuring all scheduling paths share the same validation, preservation, optimization, and publication rules.

```mermaid
flowchart TD
    A["Roster Period (OPEN / PUBLISHED)"] --> B["Holiday Synchronization (RecurringHolidayPolicy: Sun, 2nd Sat, 4th Sat)"]
    B --> C["Eligible Employee Collection (ACTIVE employees + TeamMembership + Availability)"]
    C --> D["Eligibility Validation (Employment dates, Rotation window, ADMIN & MANAGER exclusion)"]
    D --> E["Primary Assignment Slots (1..primaryCount)"]
    E --> F["Standby Assignment Slots (1..standbyCount)"]
    F --> G["Fairness & Conflict Validation (Allocator Branch-and-Bound, 1 slot/holiday)"]
    G --> H["Assignment Persistence (assignment + assignment_decision_explanation)"]
    H --> I{"Unresolved Staffing Gaps?"}
    I -->|No| J["Publication (RosterVersion -> PUBLISHED, snapshots, audit, outbox)"]
    I -->|Yes| K["Draft Retained (GenerationRun -> PARTIAL, publication blocked)"]
```

---

## 2. Input Data & Office Weekend Policy

1. **Holidays:** Loaded via `loadAssociatedActiveHolidays(period)` from `roster_period_holiday` joined with `holiday` (`status = 'ACTIVE'`, ordered by `holiday_date ASC`).
2. **Office Recurring Weekend Policy (`RecurringHolidayPolicy`):**
   - **Included automatically:** Every **Sunday** (`SUNDAY_RECURRING`), **2nd Saturday** (`SECOND_SATURDAY_RECURRING`), and **4th Saturday** (`FOURTH_SATURDAY_RECURRING`).
   - **Working days (excluded from automatic generation):** Monday–Friday and **1st, 3rd, and 5th Saturdays** (`WORKING_DAY`), unless explicitly configured as a holiday.
   - `syncRecurringHolidaysForPeriod(period, now)` checks `holidays.findByHolidayDate(d)` before creating any row, guaranteeing zero duplicate holidays or `roster_period_holiday` links.
3. **Historical Workload (`AssignmentRepository`):**
   - `effectivePrimaryCredits()`: counts distinct `(holiday_id, slot_type, slot_number)` in `PUBLISHED` versions where `slot_type = 'PRIMARY'` (Standby duties do not accrue Primary credits).
   - `lastEffectivePrimaryDates()`: max `coalesce(holiday_date_snapshot, holiday_date)` across `PUBLISHED` `PRIMARY` assignments.

---

## 3. Employee Eligibility & Exclusion Rules

Evaluated in `RosterService.validateEligibility(Employee, LocalDate)`:

1. **Active Status:** `employee.getStatus() == Employee.Status.ACTIVE`.
2. **Employment Dates:** `employmentStartDate <= holidayDate` (or null) and `employmentEndDate >= holidayDate` (or null).
3. **Rotation Eligibility Window:** `employee.isRotationEligibleOn(holidayDate)` requires `rotationEligibleFrom != null && !date.isBefore(rotationEligibleFrom) && (rotationEligibleTo == null || !date.isAfter(rotationEligibleTo))`.
4. **ADMIN and MANAGER Exclusion:** `isAdminEmployee` and `isManagerEmployee` query `user_account` → `user_role_assignment` → `app_role` for `role_code = 'ADMIN'` or `'MANAGER'` active on `holidayDate`. Both roles are excluded from Primary and Standby assignment across auto-generation, manual candidate lists, manual assignment validation, reconciliation, and replacement requests.
5. **Unavailability Validation:** `availability.findEffectiveOn(holidayDate)` excludes employees with `AvailabilityRecord.Type.UNAVAILABLE` (`APPROVED`/`ACTIVE`).
6. **Conflict Prevention:** `Allocator.usedByHoliday` enforces at most one slot per employee per holiday (no duplicate Primary, duplicate Standby, or Primary + Standby on the same date).

---

## 4. Optimization (`RosterService.Allocator`)

`Allocator` builds slots per holiday (`PRIMARY 1..P`, then `STANDBY 1..S`) and runs bounded deterministic branch-and-bound search (`SEARCH_NODE_LIMIT = 25_000`, `SEARCH_TIME_LIMIT_MILLIS = 1_500L`) with statuses `OPTIMAL`, `FEASIBLE`, `TIME_LIMIT_REACHED`, `INFEASIBLE`, `FAILED`.

Candidate solutions are compared in strict lexicographic order:
1. Maximize filled `PRIMARY` slots (`currentPrimaryAssigned`).
2. Maximize total filled slots (`currentAssigned = PRIMARY + STANDBY`).
3. Minimize descending `PRIMARY` credit vector (`fairness`: min-max workload balance across all Primary-eligible employees).
4. Maximize `sameTeamPairs` (Primary assignees on the same holiday sharing a non-null `teamId`).
5. Maximize `recency` vector (days since each employee's last `PUBLISHED` `PRIMARY` duty; `Long.MAX_VALUE` if never assigned).
6. Deterministic tie-breaker: lexicographical comparison of `SHA-256(fingerprint + "|1|" + holidayId:slotType:slotNumber + "|" + employeeCode)`.

---

## 5. Reconciliation, Publication, Manual Overrides & Explanations

- **Reconciliation (`reconcileExistingHolidays`):** Locks the `RosterPeriod`, runs `syncRecurringHolidaysForPeriod`, inserts missing `roster_period_holiday` links (`INSERT IGNORE`), preserves all `PUBLISHED`/`CURRENT` assignments on holidays where all assignees remain eligible/available and counts match, re-solves only incomplete/unassigned holidays, and publishes atomically if `unresolvedGaps` is empty.
- **Published Roster Protection:** Published `RosterVersion` rows are immutable (`SUPERSEDED` only when a newer version is published).
- **Manual Assignment:** Passes explicit `manualAssignments` per `holidayId`, validating exact slot count, optional team scope, eligibility (`validateEligibility`), unavailability, and single-slot-per-holiday uniqueness.
- **Decision Explanations (`AssignmentExplanation`):** `persistAssignmentExplanations(...)` writes one row per generated assignment in `assignment_decision_explanation` (`V31`), exposed via `GET /api/v2/assignments/{assignmentId}/explanation` (returning `"Explanation unavailable for this historical assignment"` for pre-`V31` rows).

---

## 6. Database Persistence & Troubleshooting

| Symptom | Where to Inspect |
|---|---|
| No eligible employee / `INCOMPLETE_STAFFING_GAP` | `employee` (`status`, `rotation_eligible_from`, `rotation_eligible_to`), `user_role_assignment` (`ADMIN`/`MANAGER`), `availability_record` (`UNAVAILABLE`, `APPROVED`/`ACTIVE`), `generation_run.feasibility_summary` |
| Missing weekend holiday | `RecurringHolidayPolicy.isRecurringHoliday(date)` (1st/3rd/5th Saturdays are working days by policy), `holiday`, `roster_period_holiday` |
| Existing assignments unexpectedly re-solved | `RosterService.reconcileExistingHolidays` lines 2025–2075 (partial/invalidated holidays re-solve; complete valid holidays are preserved) |
| Search limit hit | `generation_run` (`explanations`, `feasibility_summary`), `RosterService.SEARCH_NODE_LIMIT` (`25_000`) / `SEARCH_TIME_LIMIT_MILLIS` (`1_500 ms`) |
