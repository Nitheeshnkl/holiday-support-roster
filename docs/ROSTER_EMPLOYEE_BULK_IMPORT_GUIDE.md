# Holiday Support Roster — Employee Bulk Import Guide

**Endpoint:**
- Template: `GET /api/v2/employees/import-template`
- Preview: `POST /api/v2/employees/import/preview`
- Confirm: `POST /api/v2/employees/import/confirm`

---

## 1. CSV Template Columns

```csv
employee_code,first_name,last_name,email,role,team_code,team_lead_team_codes,employment_start_date,employment_end_date,status,rotation_eligible,rotation_start_date,rotation_end_date,team_membership_start_date,team_membership_end_date
EMP001,Alex,Example,alex@example.com,MEMBER,TEAM-A,,2026-01-01,,ACTIVE,true,2026-01-01,,2026-01-01,
```

| Column | Required | Accepted Values & Rules | Default When Blank |
|---|---|---|---|
| `employee_code` | Yes | Unique code, max 40 chars | — |
| `first_name` | Yes | Max 100 chars | — |
| `last_name` | Yes | Max 100 chars | — |
| `email` | Yes | Unique work email, max 254 chars | — |
| `role` | Yes | `MEMBER`, `TEAM_LEAD`, `MANAGER`, or `ADMIN` | — |
| `team_code` | Conditional | Required for `MEMBER`; must reference an `ACTIVE` team | — |
| `team_lead_team_codes` | Conditional | Required for `TEAM_LEAD` (`\|` or `;` separated active team codes) | — |
| `employment_start_date` | No | `YYYY-MM-DD` | `null` |
| `employment_end_date` | No | `YYYY-MM-DD` (`>= employment_start_date`) | `null` (open-ended) |
| `status` | No | `ACTIVE` or `INACTIVE` | `ACTIVE` |
| `rotation_eligible` | No | `true` / `false` (`yes`/`no`/`1`/`0`) | `true` for `ACTIVE` `MEMBER`/`TEAM_LEAD`/`MANAGER`; `false` for `ADMIN` or `INACTIVE` |
| `rotation_start_date` | No | `YYYY-MM-DD` | `employment_start_date` (or organization today) when `rotation_eligible=true` |
| `rotation_end_date` | No | `YYYY-MM-DD` (`>= rotation_start_date`) | `employment_end_date` (or open-ended) |
| `team_membership_start_date` | No | `YYYY-MM-DD` | `employment_start_date` (or organization today) |
| `team_membership_end_date` | No | `YYYY-MM-DD` (`>= team_membership_start_date`) | `employment_end_date` |

---

## 2. Rotation & Assignment Eligibility Rules

- An employee is eligible for **manual assignment** and **automatic assignment** on a holiday date `D` only when:
  1. `status == ACTIVE`
  2. `role != ADMIN` (`ADMIN` accounts are excluded by rotation policy; setting `rotation_eligible=true` on `ADMIN` fails validation)
  3. `rotation_eligible == true` (sets `rotation_eligible_from` and `rotation_eligible_to` on `Employee`)
  4. `D` falls within `[rotation_start_date, rotation_end_date]` and `[employment_start_date, employment_end_date]`
- **Preview Validation:** `/employees` → **Bulk import CSV** → **Preview CSV** displays per-row validation (`VALID`, `DUPLICATE`, `INVALID`), `Rotation eligible` (`Yes`/`No`), `Manual / Auto eligible` (`Manual & Auto` or `Excluded`), and the exact exclusion reason before any database write occurs.
- **Post-Import State:** Confirmed `VALID` rows create `Employee`, `UserAccount` (`PENDING`), `user_role_assignment`, and `TeamMembership` / `TeamLeadAssignment` records atomically so eligible employees immediately appear in team lists, manual holiday assignment selectors, and automatic roster generation.
