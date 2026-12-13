# Legacy `/api/v1/**` API Deprecation Guide

**Status:** `DEPRECATED` (Non-breaking compatibility mode active)  
**Sunset Enforcement:** **NONE** (No `Sunset` HTTP header is emitted; no `/api/v1/**` endpoint has been removed or altered in behavior)  
**Mechanism:** Centralized `LegacyApiDeprecationFilter` (`OncePerRequestFilter`) in `com.holidayroster.shared.web.LegacyApiDeprecationFilter`

---

## 1. Runtime Deprecation Headers

Every request matching `/api/v1/**` receives:

- `Deprecation: true`
- `Link: </api/v2/...>; rel="successor-version"` — emitted **only** when a verified, contract-compatible `/api/v2/**` endpoint exists.
- **No `Sunset` header** is emitted at runtime.
- `/api/v2/**` responses are completely unaffected.
- Request handling, response bodies, status codes, authentication, CSRF, CORS, and authorization rules for `/api/v1/**` remain unchanged.

---

## 2. Legacy Endpoints with Verified Contract-Compatible `/api/v2/**` Successors

All of these endpoints emit both `Deprecation: true` and `Link: </api/v2/...>; rel="successor-version"`:

| Legacy `/api/v1` Endpoint(s) | Controller | Verified `/api/v2` Successor | Notes |
|---|---|---|---|
| `POST /api/v1/session/login`, `logout`, `password/change`, `username/change`, `GET /me` | `SessionController` | `/api/v2/session/*` | Dual-mapped identical handler |
| `GET /api/v1/session/csrf` | `CsrfTokenController` | `/api/v2/session/csrf` | Dual-mapped identical handler |
| `GET /api/v1/session/dev-accounts` | `DevAccountsController` | `/api/v2/session/dev-accounts` | Dual-mapped identical handler |
| `POST /api/v1/employees/{employeeId}/invitations` | `AccountLifecycleController` | `/api/v2/employees/{employeeId}/invitations` | Dual-mapped identical handler |
| `PUT /api/v1/employees/{employeeId}/account-status` | `AccountLifecycleController` | `/api/v2/employees/{employeeId}/account-status` | Dual-mapped identical handler |
| `POST /api/v1/password-reset-requests`, `password-resets`, `account-activations` | `AccountLifecycleController` | `/api/v2/password-reset-requests`, `password-resets`, `account-activations` | Dual-mapped identical handler |
| `GET /api/v1/authorization/roles` | `OrganizationController` | `/api/v2/authorization/roles` | Identical `RoleList` schema |
| `GET, POST /api/v1/employees/{employeeId}/role-assignments` | `OrganizationController` | `/api/v2/employees/{employeeId}/role-assignments` | Identical `RoleAssignmentList` / `RoleAssignmentInput` |
| `GET, POST /api/v1/authorization/approval-grants*` | `ApprovalGrantController` | `/api/v2/authorization/approval-grants*` | Dual-mapped identical handler |
| `GET, POST, PATCH, DELETE /api/v1/holidays*` | `HolidayController` | `/api/v2/holidays*` | Dual-mapped identical handler |
| `/api/v1/roster-periods*`, `/api/v1/roster-versions/*`, `/api/v1/assignments/*` | `RosterController` | `/api/v2/roster-periods*`, `/api/v2/roster-versions/*`, `/api/v2/assignments/*` | Dual-mapped identical handler |
| `/api/v1/availability*` | `AvailabilityController` | `/api/v2/availability*` | Dual-mapped identical handler |
| `/api/v1/replacement-requests*` | `ReplacementController` | `/api/v2/replacement-requests*` | Dual-mapped identical handler |
| `POST /api/v1/standby-activations` | `StandbyActivationController` | `/api/v2/standby-activations` | Dual-mapped identical handler |
| `GET, POST /api/v1/handover-reports*` | `HandoverController` | `/api/v2/handover-reports*` | Dual-mapped identical handler |
| `GET, POST /api/v1/notifications*` | `NotificationController` | `/api/v2/notifications*` | Dual-mapped identical handler |
| `GET /api/v1/audit-events` | `AuditController` | `/api/v2/audit-events` | Dual-mapped identical handler |
| `GET /api/v1/duty-history` | `DutyHistoryController` | `/api/v2/duty-history` | Dual-mapped identical handler |

---

## 3. Legacy Endpoints Without Exact-Contract Successors (`Link` Omitted)

The following `OrganizationController` (`/api/v1`) endpoints emit `Deprecation: true` **without** a `Link: ...; rel="successor-version"` header because their `/api/v2` counterparts have different request or response contracts:

| Legacy Endpoint | Closest `/api/v2` Endpoint | Contract Differences |
|---|---|---|
| `GET /api/v1/employees` | `GET /api/v2/employees` | v1 returns `V1EmployeeView` (`displayName`, `rotationEligible`); v2 returns `EmployeeView` (`firstName`, `lastName`, `displayName`, `rotationEligible`, `rotationEligibleFrom`, `rotationEligibleTo`, `roleCode`). |
| `POST /api/v1/employees` | `POST /api/v2/employees` | **Preserved contract:** v1 accepts `V1EmployeeInput` (`displayName`, boolean `rotationEligible`). v2 requires `EmployeeInput` (`firstName`, `lastName`, `rotationEligibleFrom`, `rotationEligibleTo`) and enforces `@PreAuthorize("...ORG.USER.MANAGE...")`. |
| `GET /api/v1/employees/{employeeId}` | `GET /api/v2/employees/{employeeId}` | v1 returns `V1EmployeeView` without `ETag`; v2 returns `EmployeeView` with `ETag`. |
| `PATCH /api/v1/employees/{employeeId}` | `PATCH /api/v2/employees/{employeeId}` | v1 accepts `V1EmployeeInput` (`displayName`); v2 requires `EmployeeInput` (`firstName`, `lastName`). |
| `GET /api/v1/teams` | `GET /api/v2/teams` | v1 `TeamView` omits `rowVersion` and `effectiveTo` returned by v2 `TeamView`. |
| `POST /api/v1/teams` | `POST /api/v2/teams` | v1 `TeamInput` allows `name` up to `160` chars; v2 enforces `maxLength = 120` and returns v2 `TeamView`. |
| `GET /api/v1/employees/{employeeId}/team-memberships` | `GET /api/v2/employees/{employeeId}/team-memberships` | v1 returns unpaged `MembershipList(items)`; v2 returns paged `MembershipList(items, page)` with `rowVersion`. |
| `POST /api/v1/employees/{employeeId}/team-memberships` | `POST /api/v2/employees/{employeeId}/team-memberships` | v1 `TeamMembershipView` omits `rowVersion`; v2 includes `rowVersion`. |

> **Important:** `POST /api/v1/employees` and `PATCH /api/v1/employees/{employeeId}` intentionally retain their `displayName` request contract via `@Deprecated` `OrganizationController` and `OrganizationService.createLegacyEmployee` / `updateLegacyEmployee`.

---

## 4. Consumer Migration Guidance

1. **Frontend:** Already targets `/api/v2/**` (`frontend/js/api/client.js`).
2. **Dual-mapped endpoints:** Update client base paths from `/api/v1/...` to `/api/v2/...`; no payload changes are needed.
3. **Employee & Team consumers (`OrganizationController`):**
   - Split `displayName` into `firstName` and `lastName` when migrating `POST`/`PATCH /api/v1/employees` to `/api/v2/employees`.
   - Replace boolean `rotationEligible` with `rotationEligibleFrom` / `rotationEligibleTo` dates.
   - Ensure `TeamInput.name` is ≤ 120 characters for `POST /api/v2/teams`.
   - Handle `ETag` headers and paginated `MembershipList` responses on `/api/v2/employees/{employeeId}` and `/team-memberships`.

---

## 5. Proposed Future Timeline (UNAPPROVED PROPOSAL)

> **Notice:** The dates/phases below are a **proposal only** and are **not approved or enforced**. No `Sunset` header is active.

- **Phase A (Current — Active):** `Deprecation: true` + verified `Link` headers emitted; all `/api/v1/**` endpoints remain 100% functional.
- **Phase B (Proposed, Pending Consumer Audit):** Confirm zero active external `/api/v1/**` consumers via access logs / API gateway metrics.
- **Phase C (Proposed, Pending Approval):** Set an approved `Sunset` date with advance notice before retiring `/api/v1/**` mappings.
