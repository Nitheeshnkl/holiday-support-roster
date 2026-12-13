# Holiday Support Roster — SOP Implementation Report (Phase 2)

**Reference Matrix:** `docs/ROSTER_SOP_COMPLIANCE_MATRIX.md`  
**Summary:** `17` **COMPLIANT**, `3` **PARTIALLY COMPLIANT**, `4` **NOT APPLICABLE**, `0` **NON-COMPLIANT**.

---

## 1. Compliant Checkpoints Preserved (`17`)

- **Backend (`1, 2, 3, 6, 7, 9`):** Externalized URLs/config in `application.yaml`; Java Spring Security config (`SecurityConfiguration.java`); POST/PATCH/PUT with `@Valid` DTO records; JPA/`JdbcTemplate` + `ApiError`; structured `AuthenticationDiagnosticLogger` + `CorrelationIdFilter` + `AuditEvent` without logging secrets; Jakarta validation + domain invariants.
- **Database (`10, 13, 14, 15, 16`):** PKs/FKs/unique constraints across all `47` tables (`V1`–`V31`); explicit FK/lookup indexes; zero Base64 images; soft-deletion `status` columns; `created_at_utc`/`updated_at_utc` audit columns.
- **Frontend (`17, 18, 19, 21, 23, 24`):** Protected routes + server-side RBAC; zero secrets/tokens in URLs or `localStorage`/`sessionStorage`; role-scoped menus (`ADMIN`, `MANAGER`, `TEAM_LEAD`, `MEMBER`); clean logout + CSRF refresh; disabled submit buttons + skeletons + `Idempotency-Key`; explicit role-safe `createDataTable` columns.

---

## 2. Not Applicable Checkpoints (`4`)

- **SOP 4 (Hierarchical NAS storage):** No document/image file storage exists.
- **SOP 8 (Master-data cache):** Direct indexed MySQL queries avoid stale RBAC/roster cache issues.
- **SOP 12 (Stored procedures):** `0` stored procedures exist in `holiday_roster_dev`.
- **SOP 22 (Syncfusion EJS Grid):** Frontend uses accessible custom `createDataTable` (`frontend/js/components/data-table.js`).

---

## 3. Partially Compliant Checkpoints & Proposals (`3`)

| SOP | Affected Component | Current Implementation | Required / Proposed Change | Risk & Decision |
|---|---|---|---|---|
| **SOP 5** | `NotificationDeliveryWorker` | Uses `@Scheduled` with externalized `poll-delay-ms` & `reminder-poll-delay-ms` (no hardcoded cron). | Retain as-is unless IT requires external **n8n** orchestration; if required, expose a secured internal dispatch endpoint and disable polling via config. | Low risk; **no unrequested n8n infra added**. |
| **SOP 11** | `audit_event`, `notification_delivery`, `login_throttle_bucket` | Append-only growth without automated purge job. | Propose scheduled archival/purge for `notification_delivery` (>180d) and expired `login_throttle_bucket` (>30d); **never** purge published roster history or `audit_event`. | Requires IT Operations retention sign-off. |
| **SOP 20** | Browser matrix | Responsive CSS & Chromium Playwright verified across Desktop, Tablet, Mobile (`0` overflow). | Run manual smoke check in Firefox, Safari, and Edge. | Environment-dependent (non-Chromium binaries absent locally). |

---

## 4. Files Changed in Phase 1–2

- Javadocs/JSDocs only (zero runtime behavior changes): `RosterService.java`, `ReplacementService.java`, `OrganizationService.java`, `frontend/js/features/roster/roster-pages.js`.
