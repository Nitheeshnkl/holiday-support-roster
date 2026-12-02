# Assignment Engine Audit

## Existing implementation

The engine is implemented in `RosterService` and uses the `RosterPeriod`, `RosterVersion`, `RosterSlot`, `Assignment`, `GenerationRun`, `Holiday`, `Employee`, `TeamMembership`, `AvailabilityRecord`, and published assignment repositories.

The implementation uses policy version 1 and deterministic branch-and-bound allocation. Holidays are processed chronologically. Each candidate set is checked against active rotation eligibility, date availability, holiday staffing, team context, and same-holiday uniqueness. Temporary Primary workload is updated during a run; Standby assignments do not receive Primary workload credit.

## Comparator

Policy 1 follows the documented FDR rules:

1. Eligibility and availability feasibility.
2. Full-period deterministic branch-and-bound.
3. Lexicographic fairness: effective published Primary credits plus in-run Primary load.
4. Same-team pairing preference.
5. Recent assignment comparison with no-history handled as infinity.
6. Canonical stable hash as the final tie-breaker.

The implementation is deterministic for a frozen input fingerprint.

## Manual assignments

Manual assignment maps are separate from automatic allocation. Existing hard eligibility and availability checks remain mandatory. Manual assignment origin is persisted as `MANUAL`; automatic allocation origin remains `AUTOMATIC`.

Published/manual assignment history must remain visible and is not silently deleted. Published workload credits follow effective published Primary assignments.

## Transparency

Generation runs persist input fingerprints and explanation data where supported by the existing schema. Authorized users can inspect roster versions, candidates, and generation runs. Internal fairness values are not exposed to roles without roster read authorization.

## Recurring holiday integration

Sundays and the second/fourth Saturdays are hard non-working days through `RecurringHolidayPolicy`. Automatic allocation rejects ordinary allocation on them. Manual assignment revalidates the same policy. Replacement candidates and replacement requests are also excluded on recurring holidays. Existing historical published assignments are not rewritten.
