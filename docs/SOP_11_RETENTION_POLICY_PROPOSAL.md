# SOP 11 — Data Retention & Archival Policy Proposal

**Status:** **PROPOSAL ONLY — NOT APPROVED / NOT ACTIVATED**  
**Phase:** Phase 6 (Batch 4)  
**Authoritative Constraint:** **No** cleanup jobs, scheduled tasks, services, Flyway migrations, SQL cleanup scripts, or automated deletion/archival logic have been implemented or activated. Zero existing records have been deleted, archived, or modified.

---

## 1. Executive Summary & Explicit Safeguards

This document defines proposed retention rules for operational telemetry tables under **SOP 11** for separate Product Owner review and approval.

**Non-Negotiable Preservation Guarantees:**
1. **No cleanup job is being implemented** in Phase 6.
2. **No records are being deleted or archived** in Phase 6.
3. **No retention behavior is being activated** in runtime configuration or code.
4. **`audit_event` must NOT be purged** under this proposal.
5. **Published roster history (`roster_version`, `assignment`, `roster_period`, `roster_period_holiday`, `assignment_change_lineage`, `duty_history` sources) must be preserved indefinitely.**

---

## 2. Proposed Retention Rules (Pending Product Owner Approval)

| Table | Current Baseline Rows (`holiday_roster_dev`) | What It Stores | Dependent Services | Proposed Retention / Cleanup Rule | Approval Status |
|---|---:|---|---|---|---|
| `notification_delivery` | `861` | Append-only SMTP/email delivery attempt logs (`notification_outbox_id` FK, attempt timestamp, status, error text) | `NotificationDeliveryWorker`, `EmailDeliveryService` | **Proposed:** Retain operational records for **180 days**; records older than **180 days** are eligible for **archival** (preferred) or controlled purge once approved, while preserving parent `notification_outbox` summary state where required. | **PROPOSED — Requires separate Product Owner approval** |
| `login_throttle_bucket` | `4` | Ephemeral IP/account failed-login rate-limit counters and lock expiry timestamps | `LoginThrottleService` | **Proposed:** Clean up **expired** throttle bucket records older than **30 days** (`locked_until` / `window_expires_at` > 30 days in the past). Active or recently expired buckets are never touched. | **PROPOSED — Requires separate Product Owner approval** |
| `audit_event` | `87` | Immutable governance and security audit trail (logins, role changes, roster publications, replacements) | `AuditEventRepository`, `AuditController`, domain services | **Excluded from purge:** **`audit_event` must NOT be purged under this proposal.** | **PERMANENT RETENTION (No Purge)** |

---

## 3. Archival vs. Deletion Guidance

- **`notification_delivery` (> 180 days):** Archival to cold storage / export before deletion is recommended over irreversible `DELETE`, because delivery logs may be needed for troubleshooting historical notification disputes.
- **`login_throttle_bucket` (expired > 30 days):** Safe for batched deletion once expired for > 30 days, as these rows represent transient rate-limit windows with no long-term audit value (security events are already recorded in `audit_event` and application logs).
- **Existing Cleanup Jobs:** None exist in the codebase (`NotificationDeliveryWorker` only processes pending outbox deliveries; `LoginThrottleService` resets/updates buckets on demand).

---

## 4. Implementation Prerequisites (Future Phase — After Approval Only)

Before any retention job is implemented in a future approved phase:
1. Obtain explicit written Product Owner sign-off on the **180-day** (`notification_delivery`) and **30-day expired** (`login_throttle_bucket`) thresholds.
2. Confirm whether `notification_delivery` requires CSV/JSON archival export prior to deletion.
3. Implement batched, bounded deletions with dry-run metrics and `audit_event` logging of batch execution.
