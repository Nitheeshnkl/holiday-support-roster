# Backend API Integration Readiness Audit

**Audit date:** 2026-11-28
**Workspace:** `/workspaces/holiday-support-roster`
**Branch / HEAD at inspection:** `codex/backend-foundation-v3` / `19bb92905b5622eb78a773dea85bc8204256a0ba`
**Scope:** Backend source, OpenAPI, migrations, security, and existing tests. The separate Antigravity `Final_Roster` frontend was not available or inspected; the stale frontend in this workspace was intentionally ignored.

## Executive assessment

**Overall: PARTIALLY READY; integration should not assume all documented operations work in a freshly migrated database.**

- `docs/openapi.yaml` contains **136 HTTP operations on 105 paths**. Static comparison of controller mappings (including both API version aliases) found a matching controller mapping for every OpenAPI operation and no additional `/api/...` controller route absent from OpenAPI.
- Route matching does **not** establish working behavior. The original audit identified role/permission seed gaps and contract mismatches; targeted source and OpenAPI corrections are now applied in Flyway V26 and the backend contract.
- Employee provisioning now assigns the canonical `MEMBER` role from the confirmed three-role catalogue. V26 supplies the missing least-privilege team-lead/authority permissions and scoped handover-read permission.
- Roster revision creation now checks the source-version ETag under a row lock. Password reset uses persistent HMAC-keyed email/IP windows; email suppression stays indistinguishable from accepted delivery, while only the account-independent IP cap returns 429.
- Availability and holiday domain validation errors are translated to structured 422 responses. V1 membership listing is documented as its actual unpaginated compatibility shape; V2 remains paginated.
- The initial audit did not run tests. Targeted and full-suite results are recorded below only after execution for this correction task.

## Repository state and inspection method

At the initial audit inspection, `git status --short --branch` showed branch `codex/backend-foundation-v3` tracking its origin, **34 modified tracked files and 84 untracked files**, with no deleted or renamed files reported. HEAD was `19bb92905b5622eb78a773dea85bc8204256a0ba`. These pre-existing changes were preserved; this correction task adds further files and modifications, reported in its final Git inventory.

Inspected the Spring web controllers and application services under `src/main/java/com/holidayroster`, `SecurityConfiguration`, account and organization authorization resolution, `application.yaml`, migrations V1–V26, `docs/openapi.yaml`, the security/roles/confirmed-decision documentation, and relevant tests. The report's API schemas and declared status codes refer to OpenAPI component names; controller behavior is separately qualified below.

## Authentication, session, and CSRF

### Login/logout and cookies

- Login accepts username **or email** and password. Account lookup is case-insensitive. Accounts must be active/unlocked and have an active employee record. Source: [`AccountUserDetailsService`](../src/main/java/com/holidayroster/account/security/AccountUserDetailsService.java) and [`SessionController`](../src/main/java/com/holidayroster/account/web/SessionController.java).
- The session is server-side `HttpSession`; browser cookie is `JSESSIONID`, HttpOnly, SameSite=Lax, Secure by default (`SESSION_COOKIE_SECURE=true` unless overridden). No bearer-token authentication is configured.
- Successful login rotates an existing session ID, saves the security context, registers the session, records login time and returns the user, authorities, CSRF token, and onboarding state.
- Logout is authenticated, requires CSRF, invalidates the session, removes its registry entry, and clears the security context.
- Password change checks the current password, applies the password policy (at least 12 Unicode code points and at most 72 UTF-8 bytes), expires other registered sessions, rotates the current session ID, and retains the current authenticated session.
- Account deactivation and password reset expire registered sessions. This relies on the in-process Spring `SessionRegistry`; it is not a distributed session store.

### CSRF

- `GET /api/v1/session/csrf` and `GET /api/v2/session/csrf` are public bootstrap routes. They materialize a session-backed token and return `{"csrfToken":"..."}` with `Cache-Control: no-store`.
- Spring Security CSRF remains enabled for all unsafe requests, including public login, password reset, and account activation. OpenAPI requires the `X-CSRF-TOKEN` header for unsafe browser requests. Invalid/missing tokens are denied with `403`.
- `SecurityConfigurationTest#csrfBootstrapIsPublicSessionBackedAndNotCacheable`, `#bootstrappedTokenIsAcceptedInTheContractHeader`, and `#authenticatedMutationRequiresAndAcceptsCsrfToken` are relevant source tests; not run during this audit.

### Expiry/revocation

- Idle timeout is **30 minutes** (`server.servlet.session.timeout`).
- Absolute lifetime is **12 hours from authentication**, unaffected by activity. `AbsoluteSessionFilter` uses the timestamp set at login; legacy authenticated sessions without it fall back to the session creation timestamp. At or after expiry it removes registry state, invalidates the session, clears authentication, and returns `401` with code `SESSION_EXPIRED`.
- Account status changes and password reset expire the account's registered sessions. Logout invalidates the current session.
- Test sources: [`AbsoluteSessionFilterTest`](../src/test/java/com/holidayroster/account/security/AbsoluteSessionFilterTest.java), [`LoginSecurityRegressionTest`](../src/test/java/com/holidayroster/account/security/LoginSecurityRegressionTest.java), and [`SecurityConfigurationTest`](../src/test/java/com/holidayroster/shared/SecurityConfigurationTest.java).

### Login throttling

`LoginThrottleService` persists account/IP attempt buckets in `login_throttle_bucket` and locks rows transactionally for cross-instance coordination. Bucket keys are HMAC-SHA-256 hashes, not plaintext identifiers. A deployment-provided `LOGIN_THROTTLE_HMAC_SECRET` (minimum 32 bytes, same across instances) is required when throttling runs. It buckets by `HttpServletRequest.getRemoteAddr()`; it does not trust forwarded headers.

Defaults, all configurable:

| Property | Default |
|---|---:|
| `LOGIN_THROTTLE_WINDOW_SECONDS` | 300 |
| `LOGIN_THROTTLE_ACCOUNT_MAX_ATTEMPTS` | 30 |
| `LOGIN_THROTTLE_IP_MAX_ATTEMPTS` | 120 |
| `LOGIN_THROTTLE_BASE_DELAY_MS` | 250 |
| `LOGIN_THROTTLE_MAX_DELAY_MS` | 30000 |
| `LOGIN_THROTTLE_ACCOUNT_FAILURE_THRESHOLD` | 10 |
| `LOGIN_THROTTLE_ACCOUNT_LOCK_SECONDS` | 900 |
| `LOGIN_THROTTLE_IP_BLOCK_SECONDS` | 60 |

Failed logins apply capped exponential delay; after 10 consecutive failures, a temporary 15-minute account lock applies. Successful login and activation/password recovery clear account failure state. Per-window account/IP attempt caps apply additional temporary blocks. Recent code also retries transient database lock failures up to four times.

Password-reset throttling is persistent and shares the deployment HMAC secret with login throttling. The default 15-minute window permits 3 email-keyed delivery attempts and 20 source-IP attempts. An email-keyed suppression still returns the same empty `202` as an accepted request, for known and unknown addresses. The source-IP limit returns a structured `429` regardless of account existence. Successful recovery clears the email delivery window. Login throttle exceptions remain non-enumerating `401` responses.

## Authorization and organization scoping

Global route security requires authentication except the explicitly permitted login, password reset/activation, and CSRF bootstrap POST/GET routes, plus actuator health. CORS is disabled; the intended deployment is same-origin.

`OrganizationAuthorization` requires **permission + scope** for organization-wide operations; `ROLE_ADMIN` is additionally required where the call passes `adminOnly=true`. Authorities are derived server-side from effective-dated role assignments, role permissions, team-lead assignments, approval grants, and employee identity—not from request data.

Effective authorities include:

- `ROLE_<role-code>` and permission-code authorities.
- `SCOPE:OWN:<employeeId>` for the authenticated employee.
- `SCOPE:TEAM:<teamId>` for active team-lead scopes.
- `SCOPE:ORG` for accounts with the effective `ADMIN` role.
- `REPLACEMENT.APPROVE` and `SCOPE:REPLACEMENT:...` for valid approval grants.

Resource-level service checks further restrict employee, availability, roster, history, replacement, handover, and approval-grant access. Team visibility is based on effective membership dates. Replacement approval checks scope, grant validity, request state, and recusal (requester and affected employee cannot approve; proposed candidate is excluded by grant validation).

Seeded application role codes are exactly `ADMIN`, `TEAM_LEAD`, and `MEMBER` in V14. V26 completes the required permission catalogue and mappings: `ORG.TEAM_LEAD.MANAGE` and `ORG.AUTHORITY.MANAGE` are ADMIN-only; `HANDOVER.READ` and `DUTY.REPORT.READ` are mapped to the three roles, with service-level resource scope checks still required. The v2 `TEAM_LEAD` role does not receive administrator management permissions or replacement approval authority by default.

## API-wide request, response, and error conventions

- OpenAPI global security uses the session cookie. Unsafe requests require CSRF.
- Pagination defaults to `page=0`, `pageSize=25`; controllers commonly cap `pageSize` at 100. Paginated outputs use `{items, page}`, where `page` carries number, size, totalElements, and totalPages. Some v1 compatibility endpoints do not follow this shape (see discrepancy below).
- Conditional updates use `If-Match` entity tags, normally quoted row-version values. Generation, publication, revisions, replacement requests/decisions, and invitations use `Idempotency-Key` where documented.
- Request/response schema names below are the `components.schemas` names from OpenAPI. Exact property definitions, enums, required fields, and constraints are in `docs/openapi.yaml`; the relevant Java records are in the linked controllers.
- Runtime error envelope is `Error`: `code`, `message`, optional `fieldErrors[{field,code,message}]`, `correlationId`, and `timestamp`. Common runtime mapping: malformed input/type `400`; unauthenticated/bad credentials `401`; missing authority or CSRF `403`; missing/hidden resource `404`; stale ETag/state/idempotency conflict `409`; bean/business validation `422`; unhandled exception `500` sanitized. Unsupported HTTP methods return `405`. Actual status depends on the thrown branch and is not guaranteed solely by the endpoint's OpenAPI list.

## Endpoint inventory

Every listed route has a controller mapping. Unless noted otherwise, paired v1/v2 routes have the same purpose and status; schema differences are called out. The `401/403/404/409/422` responses are the OpenAPI-declared error responses for each operation as shown, not a promise that every possible runtime error is listed.

### Sessions and account lifecycle

| Method and exact path(s) | Request / required inputs | OpenAPI success response | Auth / authorization |
|---|---|---|---|
| `POST /api/v1/session/login`; `POST /api/v2/session/login` | `LoginRequest` (`username`, `password`); CSRF | `200 Session`; declared `401, 422` | Public, but CSRF required |
| `POST /api/v1/session/logout`; `POST /api/v2/session/logout` | CSRF | `204`; declared `401` | Authenticated session |
| `GET /api/v1/session/me`; `GET /api/v2/session/me` | — | `200 Session`; declared `401` | Authenticated session |
| `POST /api/v1/session/password/change`; `POST /api/v2/session/password/change` | `PasswordChangeInput`; CSRF | `204`; declared `401, 422` | Authenticated; own account |
| `GET /api/v1/session/csrf`; `GET /api/v2/session/csrf` | — | `200 CsrfTokenResponse` | Public; creates/uses session |
| `POST /api/v1/password-reset-requests`; `POST /api/v2/password-reset-requests` | `PasswordResetRequestInput` (`email`); CSRF | `202`; `429` only for source-IP cap | Public; email-keyed suppression remains non-enumerating and returns 202 |
| `POST /api/v1/password-resets`; `POST /api/v2/password-resets` | `PasswordResetInput` (`token`, `newPassword`); CSRF | `204`; declared `422` | Public single-use reset token |
| `POST /api/v1/employees/{employeeId}/invitations`; `POST /api/v2/employees/{employeeId}/invitations` | `Idempotency-Key`; CSRF; no body | `202`; declared `403, 404, 409` | Authenticated; `ACCOUNT.INVITE` + ORG scope |
| `POST /api/v1/account-activations`; `POST /api/v2/account-activations` | `AccountActivationInput` (`token`, `newPassword`); CSRF | `204`; declared `422` | Public single-use activation token |
| `PUT /api/v1/employees/{employeeId}/account-status`; `PUT /api/v2/employees/{employeeId}/account-status` | `AccountStatusInput` (`active`), `If-Match`; CSRF | `200`; OpenAPI declares no response schema, but controller returns an account-status JSON body; declared `403, 409` | `ACCOUNT.STATUS.MANAGE` + ORG scope |

Account tokens are random, hashed at rest, single use; invitation token expiry is 24 hours and password-reset expiry is 30 minutes. Invitation and reset email delivery depends on outbox/SMTP configuration.

### Approval authority grants

| Method and exact path(s) | Request / inputs | OpenAPI success response | Auth / authorization |
|---|---|---|---|
| `GET /api/v1/authorization/approval-grants`; `GET /api/v2/authorization/approval-grants` | `page`, `pageSize` | `200 ApprovalGrantList`; declared `403` | Authenticated; ORG authority manager or constrained to own active approval scope |
| `POST /api/v1/authorization/approval-grants`; `POST /api/v2/authorization/approval-grants` | `ApprovalGrantInput`; CSRF | `201 ApprovalGrant`; declared `403, 422` | `ORG.AUTHORITY.MANAGE` + ORG scope; grantor cannot self-grant |
| `POST /api/v1/authorization/approval-grants/{grantId}/revoke`; `POST /api/v2/authorization/approval-grants/{grantId}/revoke` | `If-Match`; CSRF | `204`; declared `403, 404, 409` | `ORG.AUTHORITY.MANAGE` + ORG scope |

Grant input identifies an account, `TEAM` or `ORGANISATION` scope, optional team `scopeId`, inclusive validity dates, and reason.

### Employee, team, membership, team-lead, and role management

| Method and exact path(s) | Request / inputs | OpenAPI success response | Auth / authorization |
|---|---|---|---|
| `GET /api/v1/employees`; `GET /api/v2/employees` | `page`, `pageSize`, optional `active` | `200 V1EmployeePage` (v1); `200 EmployeePage` (v2); declared `403` | `ORG.USER.READ` plus own/team/ORG scope |
| `POST /api/v1/employees` | `V1EmployeeInput` (`employeeCode`, `displayName`, `workEmail`, employment dates, `rotationEligible`); CSRF | `201 V1Employee`; declared `403, 422` | Authenticated; service requires `ORG.USER.MANAGE` + admin ORG scope |
| `POST /api/v2/employees` | `EmployeeInput` (`employeeCode`, `firstName`, `lastName`, `workEmail`, employment and rotation eligibility dates); CSRF | `201 Employee`; declared `403, 422` | `ORG.USER.MANAGE` + admin ORG scope |
| `GET /api/v1/employees/{employeeId}`; `GET /api/v2/employees/{employeeId}` | `employeeId` | `200 V1Employee` / `Employee`; declared `404` | `ORG.USER.READ` and allowed own/team/ORG resource scope |
| `PATCH /api/v1/employees/{employeeId}`; `PATCH /api/v2/employees/{employeeId}` | Version-specific employee input; `If-Match`; CSRF | `200 V1Employee` / `Employee`; declared `409, 422` | `ORG.USER.MANAGE` + admin ORG scope |
| `PATCH /api/v2/employees/{employeeId}/lifecycle` | `EmployeeLifecycleInput` (`active`); `If-Match`; CSRF | `200 Employee`; declared `403, 404, 409` | `ORG.USER.MANAGE` + admin ORG scope; employee lifecycle/session revocation |
| `GET /api/v1/teams`; `GET /api/v2/teams` | `page`, `pageSize` | `200 TeamList` | Authenticated; organization/team scope and read permission |
| `POST /api/v1/teams`; `POST /api/v2/teams` | Version-specific team input (`code`, `name`); CSRF | `201 Team`; declared `422` | `ORG.TEAM.MANAGE` + admin ORG scope |
| `PATCH /api/v2/teams/{teamId}` | `TeamUpdateInput` (`code`, `name`, `active`, `effectiveTo`); `If-Match`; CSRF | `200 Team`; declared `403, 404, 409, 422` | `ORG.TEAM.MANAGE` + admin ORG scope |
| `GET /api/v1/employees/{employeeId}/team-memberships`; `GET /api/v2/employees/{employeeId}/team-memberships` | v1 returns the complete history without pagination; v2 accepts `page`, `pageSize` | `200 V1TeamMembershipList` (v1); `200 TeamMembershipList` (v2) | `ORG.USER.READ` + employee scope |
| `POST /api/v1/employees/{employeeId}/team-memberships`; `POST /api/v2/employees/{employeeId}/team-memberships` | `TeamMembershipInput` (`teamId`, `effectiveFrom`, optional `effectiveTo`); CSRF | `201 TeamMembership`; declared `422` | `ORG.MEMBERSHIP.MANAGE` + admin ORG scope |
| `PATCH /api/v2/employees/{employeeId}/team-memberships/{membershipId}` | `TeamMembershipCorrectionInput` (`effectiveFrom`, `effectiveTo`, `reason`); `If-Match`; CSRF | `200 TeamMembership`; declared `403, 404, 409, 422` | `ORG.MEMBERSHIP.MANAGE` + admin ORG scope; future membership correction |
| `POST /api/v2/employees/{employeeId}/team-memberships/{membershipId}/end` | `TeamMembershipEndInput` (`effectiveTo`, `reason`); `If-Match`; CSRF | `200 TeamMembership`; declared `403, 404, 409, 422` | `ORG.MEMBERSHIP.MANAGE` + admin ORG scope |
| `GET /api/v2/teams/{teamId}/team-lead-assignments` | `teamId`, `page`, `pageSize` | `200 TeamLeadAssignmentList`; declared `401, 403, 404` | `ORG.USER.READ` and team/ORG scope |
| `POST /api/v2/teams/{teamId}/team-lead-assignments` | `TeamLeadAssignmentInput` (`employeeId`, `effectiveFrom`); `If-Match`; CSRF | `201 TeamLeadAssignment`; declared `400, 401, 403, 404, 409, 422` | `ORG.TEAM_LEAD.MANAGE` + admin ORG scope |
| `POST /api/v2/teams/{teamId}/team-lead-assignments/{assignmentId}/replacement` | `TeamLeadReplacementInput`; `If-Match`; CSRF | `200 TeamLeadAssignment`; declared `400, 401, 403, 404, 409, 422` | `ORG.TEAM_LEAD.MANAGE` + admin ORG scope |
| `POST /api/v2/teams/{teamId}/team-lead-assignments/{assignmentId}/terminate` | `TeamLeadTerminationInput`; `If-Match`; CSRF | `200 TeamLeadAssignment`; declared `400, 401, 403, 404, 409, 422` | `ORG.TEAM_LEAD.MANAGE` + admin ORG scope |
| `PATCH /api/v2/teams/{teamId}/team-lead-assignments/{assignmentId}` | `TeamLeadAssignmentCorrectionInput`; `If-Match`; CSRF | `200 TeamLeadAssignment`; declared `400, 401, 403, 404, 409, 422` | `ORG.TEAM_LEAD.MANAGE` + admin ORG scope |
| `GET /api/v1/authorization/roles`; `GET /api/v2/authorization/roles` | `page`, `pageSize` | `200 RoleList` | Authenticated; visible/effective role catalogue |
| `GET /api/v1/employees/{employeeId}/role-assignments`; `GET /api/v2/employees/{employeeId}/role-assignments` | `employeeId`, `page`, `pageSize` | `200 RoleAssignmentList` | Authenticated; employee scope |
| `POST /api/v1/employees/{employeeId}/role-assignments`; `POST /api/v2/employees/{employeeId}/role-assignments` | `RoleAssignmentInput` (`roleId`, `effectiveFrom`, optional `effectiveTo`); CSRF | `201 RoleAssignment`; declared `422` | `ORG.ROLE.MANAGE` + admin ORG scope |

Role assignments are effective-dated; role catalog and assignment are database-backed. **V1 membership-list discrepancy:** the v1 controller accepts no `page`/`pageSize` and returns `MembershipList {items}` without page metadata, while OpenAPI declares pagination and `TeamMembershipList` with page metadata. The v2 route does page/slice and returns page metadata.

### Organization settings

| Method and exact path | Request / inputs | OpenAPI success response | Auth / authorization |
|---|---|---|---|
| `GET /api/v2/organization/settings` | — | `200 OrganizationSettings`; declared `403, 404` | `ORG.USER.READ` + admin ORG scope |
| `PUT /api/v2/organization/settings` | `OrganizationSettingsInput` (`organizationName`, `timezoneId`, `localeCode`); optional `If-Match`; CSRF | `200 OrganizationSettings`; declared `403, 409, 422` | `ORG.USER.MANAGE` + admin ORG scope |

When settings do not yet exist, omit `If-Match` to initialize the single-row setting. When they exist, the matching ETag is required. Invalid IANA timezone is rejected. Business date uses persisted organization timezone, falling back to `ORGANIZATION_TIMEZONE` until initialized.

### Holiday calendar and availability

| Method and exact path(s) | Request / inputs | OpenAPI success response | Auth / authorization |
|---|---|---|---|
| `GET /api/v1/holidays`; `GET /api/v2/holidays` | Optional `fromDate`, `toDate`, `page`, `pageSize` | `200 HolidayList` | `CALENDAR.READ` |
| `POST /api/v1/holidays`; `POST /api/v2/holidays` | `HolidayInput` (`name`, `holidayDate`, `primaryCount`, `standbyCount`, optional duty-window bounds); CSRF | `201 Holiday`; declared `422` | `CALENDAR.MANAGE` + ORG scope |
| `PATCH /api/v1/holidays/{holidayId}`; `PATCH /api/v2/holidays/{holidayId}` | `HolidayInput`; `If-Match`; CSRF | `200 Holiday`; declared `409` | `CALENDAR.MANAGE` + ORG scope |
| `GET /api/v1/availability`; `GET /api/v2/availability` | Optional `employeeId`, `fromDate`, `toDate`, `page`, `pageSize` | `200 AvailabilityList` | `AVAILABILITY.READ` plus own/team/ORG scope |
| `POST /api/v1/availability`; `POST /api/v2/availability` | `AvailabilityInput` (`employeeId` optional for self, type, start/end dates, reason code, note); CSRF | `201 Availability`; declared `422` | Own: `AVAILABILITY.MANAGE_OWN`; on behalf: explicit scoped grant |
| `PATCH /api/v1/availability/{availabilityId}`; `PATCH /api/v2/availability/{availabilityId}` | `AvailabilityInput`; `If-Match`; CSRF | `200 Availability`; declared `403, 404, 409, 422` | Own permission or explicit on-behalf grant covering new interval |
| `POST /api/v1/availability/{availabilityId}/withdraw`; `POST /api/v2/availability/{availabilityId}/withdraw` | `If-Match`; CSRF | `204`; declared `409` | Own permission or explicit on-behalf grant |
| `GET /api/v2/availability/on-behalf-grants` | — | `200 array<AvailabilityOnBehalfGrant>`; declared `403` | Admin ORG `ORG.USER.MANAGE` |
| `POST /api/v2/availability/on-behalf-grants` | `AvailabilityOnBehalfGrantInput`; CSRF | `201 AvailabilityOnBehalfGrant`; declared `403, 409, 422` | Admin ORG `ORG.USER.MANAGE` |
| `POST /api/v2/availability/on-behalf-grants/{grantId}/revoke` | `AvailabilityGrantRevocationInput` (`reason`); `If-Match`; CSRF | `200 AvailabilityOnBehalfGrant`; declared `403, 404, 409` | Admin ORG `ORG.USER.MANAGE` |

Holiday date/Primary/Standby staffing cannot be changed directly if referenced by a current published roster; a roster revision preserves snapshot identity. There is no DELETE holiday operation in OpenAPI or controller mapping. Invalid availability intervals and holiday duty windows are now translated from domain `IllegalArgumentException` to `OrganizationValidationException`, yielding the structured 422 error envelope.

### Roster periods, generation, assignments, revision, and publication

| Method and exact path(s) | Request / inputs | OpenAPI success response | Auth / authorization |
|---|---|---|---|
| `GET /api/v1/roster-periods`; `GET /api/v2/roster-periods` | `page`, `pageSize` | `200 RosterPeriodList` | `ROSTER.READ` and OWN/TEAM/ORG scope |
| `POST /api/v1/roster-periods`; `POST /api/v2/roster-periods` | `RosterPeriodInput` (`periodCode`, `periodName`, `startDate`, `endDate`); CSRF | `201 RosterPeriod`; declared `422` | `ROSTER.GENERATE` + ORG scope |
| `POST /api/v1/roster-periods/{periodId}/generate`; `POST /api/v2/roster-periods/{periodId}/generate` | `Idempotency-Key`; optional `GenerationRequest` (`algorithmVersion`, `policyVersion`); CSRF | `201 GenerationResult`; declared `409, 422` | `ROSTER.GENERATE` + ORG scope |
| `GET /api/v1/roster-periods/{periodId}/roster`; `GET /api/v2/roster-periods/{periodId}/roster` | Optional `status`, `versionId` | `200 Roster`; declared `404` | `ROSTER.READ` and OWN/TEAM/ORG resource scope |
| `GET /api/v1/roster-periods/{periodId}/generation-runs`; `GET /api/v2/roster-periods/{periodId}/generation-runs` | `page`, `pageSize` | `200 GenerationRunList` | `ROSTER.READ` + ORG scope |
| `GET /api/v1/roster-versions/{versionId}/assignment-candidates`; `GET /api/v2/roster-versions/{versionId}/assignment-candidates` | Required `holidayId`, `slotType`, `slotNumber`; `page`, `pageSize` | `200 AssignmentCandidateList`; declared `403, 404, 409, 422` | `ROSTER.MANUAL_ASSIGN` + ORG scope; draft only |
| `POST /api/v1/roster-versions/{versionId}/assignments`; `POST /api/v2/roster-versions/{versionId}/assignments` | `DraftAssignmentInput`; `If-Match`; CSRF | `201 Assignment`; declared `403, 404, 409, 422` | `ROSTER.MANUAL_ASSIGN` + ORG scope |
| `PATCH /api/v1/roster-versions/{versionId}/assignments/{assignmentId}`; `PATCH /api/v2/roster-versions/{versionId}/assignments/{assignmentId}` | `AssignmentChangeInput`; `If-Match`; CSRF | `200 Assignment`; declared `409, 422` | `ROSTER.MANUAL_ASSIGN` + ORG scope |
| `POST /api/v1/roster-versions/{versionId}/publish`; `POST /api/v2/roster-versions/{versionId}/publish` | `If-Match`, `Idempotency-Key`; CSRF | `200 RosterVersion`; declared `409, 422` | `ROSTER.PUBLISH` + ORG scope |
| `POST /api/v1/roster-versions/{versionId}/revisions`; `POST /api/v2/roster-versions/{versionId}/revisions` | `RosterRevisionInput` (`reason`, non-empty `changes`); source version `If-Match`; `Idempotency-Key`; CSRF | `201 RosterVersion`; stale ETag `409`; declared `403, 409, 422` | `ROSTER.REVISE` + ORG scope |

Revision creation locks the source version and verifies `If-Match` against its current row version before replaying or creating an idempotent request. A stale precondition returns the structured 409 conflict. OpenAPI now documents that source-version condition.

Generation uses algorithm `deterministic-branch-bound-1`, policy version `1`, and recorded input fingerprints/snapshots. Eligibility considers active employment, rotation eligibility, effective membership, availability, and one assignment per employee per holiday. Fairness is based on effective published **Primary** credits; Standby assignments earn no Primary credit. Tie-breaks follow the confirmed decision register (fairness vector, same-team pairing, recency, stable canonical tie-break). Generation returns explanations and staffing gaps; incomplete staffing creates a partial draft and blocks publication. Published versions are immutable; revision creates a child with `parentVersionId` and snapshot lineage.

### Replacement requests, Standby activation, and vacancy resolution

| Method and exact path(s) | Request / inputs | OpenAPI success response | Auth / authorization |
|---|---|---|---|
| `GET /api/v1/replacement-requests`; `GET /api/v2/replacement-requests` | Optional `status`, `page`, `pageSize` | `200 ReplacementRequestList` | Request participant/approval scope plus replacement read/request permission |
| `POST /api/v1/replacement-requests`; `POST /api/v2/replacement-requests` | `ReplacementRequestInput` (`originalAssignmentId`, `reason`); `Idempotency-Key`; CSRF | `201 ReplacementRequest`; declared `409, 422` | `REPLACEMENT.REQUEST_OWN`; own published Primary only |
| `GET /api/v1/replacement-requests/{requestId}/candidates`; `GET /api/v2/replacement-requests/{requestId}/candidates` | `requestId`, `page`, `pageSize` | `200 CandidateList`; declared `403, 404, 409` | Visible participant/authorized approver; valid scoped approval grant for candidate view |
| `POST /api/v1/replacement-requests/{requestId}/decision`; `POST /api/v2/replacement-requests/{requestId}/decision` | `ReplacementDecisionInput` (`decision`, optional `replacementEmployeeId`, `reason`); `If-Match`, `Idempotency-Key`; CSRF | `200 ReplacementRequest`; declared `403, 409, 422` | Explicit `REPLACEMENT.APPROVE` grant in matching scope; recusal and eligibility rechecked |
| `POST /api/v1/standby-activations`; `POST /api/v2/standby-activations` | `StandbyActivationInput` (`standbyAssignmentId`, `primaryAssignmentId`, `reason`); CSRF | `201 StandbyActivation`; declared `422` | `STANDBY.ACTIVATE` plus own/team/ORG resource scope |
| `GET /api/v2/standby-vacancies` | Optional `status` | `200 array<StandbyVacancy>`; declared `401, 403` | `ROSTER.READ` + ORG scope |
| `POST /api/v2/standby-vacancies/{vacancyId}/resolve` | `StandbyVacancyResolutionInput` (`employeeId`, `reason`); `If-Match`; CSRF | `200 StandbyVacancy`; declared `401, 403, 404, 409, 422` | `ROSTER.MANUAL_ASSIGN` + ORG scope |

Replacement decisions require manager approval. The next eligible designated Standby is recommended first; a manager can choose another eligible, available candidate. An ordinary non-Standby replacement creates and publishes a child version; its assignment change is recorded. When designated Standby is promoted, the source standby designation is retained in parent history, the child draft records the promotion and creates an **OPEN vacancy**. A manager must manually resolve that vacancy with an eligible employee and reason, then publish the draft; there is no automatic refill. Standby activation endpoint records activation history for same published roster/holiday Primary+Standby; it is not a post-duty completion workflow and does not by itself rewrite the roster.

### Duty history, handover, notifications, audit, Help Centre, onboarding

| Method and exact path(s) | Request / inputs | OpenAPI success response | Auth / authorization |
|---|---|---|---|
| `GET /api/v1/duty-history`; `GET /api/v2/duty-history` | Required `dimension`; optional `employeeId`, `fromDate`, `toDate`; `page`, `pageSize` | `200 DutyHistoryPage` | `DUTY.REPORT.READ` plus OWN/TEAM/ORG scope |
| `GET /api/v1/handover-reports`; `GET /api/v2/handover-reports` | Optional `assignmentId`; `page`, `pageSize` | `200 HandoverList` | `HANDOVER.READ` and own/team/ORG scope |
| `POST /api/v1/handover-reports`; `POST /api/v2/handover-reports` | `HandoverInput` (`assignmentId`, summary, optional superseded report and items); CSRF | `201 Handover`; declared `422` | `HANDOVER.CREATE`; current user's published assignment only |
| `GET /api/v1/handover-reports/{handoverId}`; `GET /api/v2/handover-reports/{handoverId}` | `handoverId` | `200 Handover`; declared `404` | `HANDOVER.READ` plus author/assignment/team/ORG scope |
| `GET /api/v1/notifications`; `GET /api/v2/notifications` | `page`, `pageSize` | `200 NotificationList` | Authenticated; only current account's notifications |
| `POST /api/v1/notifications/{notificationId}/read`; `POST /api/v2/notifications/{notificationId}/read` | `notificationId`; CSRF | `204`; declared `404` | Authenticated; recipient-owned notification only |
| `GET /api/v1/notifications/unread-count`; `GET /api/v2/notifications/unread-count` | — | `200 UnreadCount` | Authenticated; own account |
| `GET /api/v1/audit-events`; `GET /api/v2/audit-events` | Optional `fromDate`, `toDate`; `page`, `pageSize` | `200 AuditEventPage`; declared `403` | `AUDIT.READ` + ORG scope |
| `GET /api/v1/onboarding/progress`; `GET /api/v2/onboarding/progress` | — | `200 Onboarding` | Authenticated; own account |
| `PATCH /api/v1/onboarding/progress`; `PATCH /api/v2/onboarding/progress` | `OnboardingInput` (`walkthroughId`, `currentStep`, `status`); CSRF | `200 Onboarding`; declared `422` | Authenticated; own account |
| `GET /api/v1/help/articles`; `GET /api/v2/help/articles` | Optional `q`, `categoryId`; `page`, `pageSize` | `200 HelpArticleList` | Authenticated; published role-visible content |
| `POST /api/v1/help/articles`; `POST /api/v2/help/articles` | `HelpArticleInput`; CSRF | `201 HelpArticle`; declared `422` | `HELP.MANAGE` + ORG scope |
| `GET /api/v1/help/articles/{articleId}`; `GET /api/v2/help/articles/{articleId}` | `articleId` | `200 HelpArticle`; declared `404` | Authenticated; published article visible to caller's effective role |
| `PATCH /api/v1/help/articles/{articleId}`; `PATCH /api/v2/help/articles/{articleId}` | `HelpArticleInput`; CSRF | `200 HelpArticle`; declared `422` | `HELP.MANAGE` + ORG scope; creates a new article version |

The notification inbox is persistent and recipient-scoped. A scheduled worker claims pending email outbox entries, records delivery attempts, and retries with backoff; external delivery requires mail settings. Audit query is organization-only. Help/article and onboarding records are database-backed, role-filtered, and progress is versioned by walkthrough.

## OpenAPI/source comparison

| Finding | Evidence and integration impact |
|---|---|
| Route coverage | All 136 documented method/path operations matched controller mappings after expanding v1/v2 mapping arrays and normalizing path parameter names and trailing slashes. No undocumented `/api/...` controller operation was found. This is a static mapping check, not a runtime test. |
| Holiday path variable spelling | OpenAPI uses `/holidays/{holidayId}`; the controller annotation names it `{id}`. URI shape is equivalent; clients should use the documented `holidayId` placeholder name in route templates. |
| V1 team membership list | Resolved in OpenAPI: v1 now declares no paging parameters and the `V1TeamMembershipList` response; v2 retains paginated `TeamMembershipList`. |
| Roster revision conditional header | Resolved in controller/service: required `If-Match` is checked against the locked source version; stale value is a 409. |
| Password reset throttling | Resolved: HMAC-keyed persistent email and IP windows use `login_throttle_bucket`; email suppression retains non-enumerating 202 and only the account-independent IP cap returns 429. |
| Employee role code | Resolved: service assigns canonical `MEMBER`; V26 gives `MEMBER` the intended `DUTY.REPORT.READ` mapping instead of relying on the nonexistent `EMPLOYEE` role referenced by V22. Fresh-migration account provisioning is covered by the MySQL integration test. |
| Team lead permission seed | Resolved: V26 provisions `ORG.TEAM_LEAD.MANAGE` for `ADMIN` only. The endpoint still requires ADMIN role and ORG scope; `TEAM_LEAD` does not receive this authority. |
| Approval-grant administrator | Resolved: V26 maps `ORG.AUTHORITY.MANAGE` to `ADMIN` only. `REPLACEMENT.APPROVE` remains a separate explicit scoped grant, with self-grant prohibited. |
| Handover read permission | Resolved: V26 maps `HANDOVER.READ` to the three seeded roles; HandoverService continues to require assignment/team/ORG resource scope. |
| Error schema/status variance | OpenAPI reuses the `Error` component for documented failures. Runtime advice also returns structured errors for 400, 405, and 500; endpoint-specific declared status coverage varies. Generic validation/business exceptions become 422, stale-state conflicts 409, and access failures 403. |
| Health endpoint | `/actuator/health` (including health subpaths configured by Actuator) is public and exposed, but not part of `docs/openapi.yaml`; treat as operational, not product API. |

## Workflow implementation assessment

| Workflow | Source-based status | Notes for integration |
|---|---|---|
| Employee/team/membership management | **Implemented with compatibility split** | Fresh-migration employee creation provisions the `MEMBER` role. Team-lead administration is ADMIN-only with ORG scope; v1 membership remains unpaginated and v2 paginates. |
| Role catalogue/assignment | **Implemented** | Effective-dated role reads/writes; canonical default `MEMBER`; V26 permission mappings preserve ADMIN/TEAM_LEAD/MEMBER separation. |
| Holiday calendar | **Implemented with limitations** | Reads/create/update; counts/date validation; no DELETE operation. Published snapshot-referenced date/staffing changes require revision. Invalid create-time business input maps to structured 422. |
| Availability | **Implemented** | Own and explicitly granted on-behalf create/update/withdraw; scoped reads; generation checks effective unavailability. Invalid creation intervals map to structured 422. |
| Allocation/fairness | **Implemented in source; runtime unverified here** | Deterministic global allocator; published Primary-only fairness; Standby distinct and no credit; availability/eligibility/hard one-per-holiday constraints; generation explanations and gaps. |
| Draft and publication | **Implemented in source; runtime unverified here** | Draft generation/manual assignment, candidate listing, ETags, idempotency, completeness checks, publication, immutable version lineage/snapshots. |
| Replacement | **Implemented in source; role provisioning blocks approval setup** | Request, candidate recommendation, scoped manager decision, recusal, validation, assignment history, notifications/audit. To exercise manager workflow, provision `ORG.AUTHORITY.MANAGE` to an administrator and scoped `REPLACEMENT.APPROVE` grants; the former is missing from inspected role mappings. |
| Standby vacancy | **Implemented as manager-resolved** | Standby promotion preserves parent history and creates a child draft plus OPEN vacancy. Manager-selected alternative is persisted with reason; no automatic refill. UI must expose the v2 vacancy list/resolve routes and publish the draft. |
| Standby activation | **Record-only, intentionally limited** | Persists an activation record tied to a published same-holiday/version Standby and Primary, with actor/reason. It does not record post-holiday completion or change fairness credit. |
| Notifications | **Partial / external delivery dependent** | Inbox/read/unread and outbox worker exist. SMTP/provider configuration is external; no product API to retry failed delivery is exposed. |
| Audit | **Read workflow implemented** | Append-only audit records and scoped history query exist. Read depends on `AUDIT.READ` and ORG scope. |
| Handover | **Implemented with scoped access** | Submit/get/list and append-only correction/addendum lineage exist. V26 seeds `HANDOVER.READ`; service continues to constrain results to author/assignment/team/ORG scope. |
| Help/onboarding | **Implemented in source; seed/content dependent** | Published role-filtered help and per-user progress are database-backed. Usable walkthrough/article content must exist in the DB; no content-authoring endpoint exists for walkthroughs/categories. |

## Deployment and database requirements

### Required/runtime configuration

From [`application.yaml`](../src/main/resources/application.yaml):

- `DB_URL`, `DB_APP_USERNAME`, `DB_APP_PASSWORD` — application connection.
- `DB_MIGRATION_USERNAME`, `DB_MIGRATION_PASSWORD` — Flyway principal with schema privileges; `DB_MIGRATION_URL` optional, defaults to `DB_URL`.
- `ORGANIZATION_TIMEZONE` — required valid IANA zone until an authorized administrator initializes persisted organization settings.
- `LOGIN_THROTTLE_HMAC_SECRET` — deployment-specific secret, at least 32 bytes and shared across instances.
- `SESSION_COOKIE_SECURE` — defaults true; only disable for a controlled local development environment.
- Optional pool settings: `DB_POOL_MAX_SIZE` (10), `DB_POOL_MIN_IDLE` (2).
- Optional throttle overrides: `LOGIN_THROTTLE_WINDOW_SECONDS`, `LOGIN_THROTTLE_ACCOUNT_MAX_ATTEMPTS`, `LOGIN_THROTTLE_IP_MAX_ATTEMPTS`, `LOGIN_THROTTLE_ACCOUNT_FAILURE_THRESHOLD`, `LOGIN_THROTTLE_ACCOUNT_LOCK_SECONDS`, `LOGIN_THROTTLE_IP_BLOCK_SECONDS`, `LOGIN_THROTTLE_BASE_DELAY_MS`, `LOGIN_THROTTLE_MAX_DELAY_MS`.
- Absolute/idle defaults: `security.session.absolute-timeout=12h` and `server.servlet.session.timeout=30m`.
- Mail/outbox settings accessed by code/Spring Mail: `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `APP_MAIL_FROM`, `APP_PUBLIC_BASE_URL`; worker delay can be set with `APP_NOTIFICATION_POLL_DELAY_MS` (default 60000 ms).

### Database setup

- MySQL 8.4-compatible schema; Flyway migrations V1 through V26 are present under `src/main/resources/db/migration`. Application Hibernate schema mode is `validate`; SQL initialization is disabled.
- Provision separate migration and application DB principals. The runtime principal must have only the documented table-level DML grants; do not grant it Flyway DDL or DELETE privileges. `login_throttle_bucket` requires runtime SELECT/INSERT/UPDATE.
- A disposable MySQL 8.4 Testcontainers database successfully applied the fresh Flyway migration sequence through V26 in the integration tests. No personal database was accessed or modified.
- Testcontainers integration tests require Docker; the suite may be skipped when Docker is unavailable.

## Test coverage and latest execution

Relevant existing tests include:

- [`SecurityConfigurationTest`](../src/test/java/com/holidayroster/shared/SecurityConfigurationTest.java): public routes, CSRF, protected routes, organization authorization and response envelope behavior.
- [`ApiExceptionHandlerTest`](../src/test/java/com/holidayroster/shared/ApiExceptionHandlerTest.java): validation, generic errors, malformed requests, and generic login/throttle errors.
- [`AbsoluteSessionFilterTest`](../src/test/java/com/holidayroster/account/security/AbsoluteSessionFilterTest.java): valid session, absolute boundary, activity not extending expiry.
- [`LoginSecurityRegressionTest`](../src/test/java/com/holidayroster/account/security/LoginSecurityRegressionTest.java): logout, deactivation revocation, recovery reset.
- [`MySqlPersistenceIntegrationTest`](../src/test/java/com/holidayroster/integration/MySqlPersistenceIntegrationTest.java): database migrations/persistence, allocator/replacement persistence, throttle windows and concurrency.
- [`RosterAllocatorTest`](../src/test/java/com/holidayroster/roster/application/RosterAllocatorTest.java): primary fairness and standby-credit separation.
- [`StandbyVacancyTest`](../src/test/java/com/holidayroster/replacement/StandbyVacancyTest.java): promotion creates open vacancy; explicit resolution only.

Latest executed commands:

- `mvn -Dtest=MySqlPersistenceIntegrationTest test` — passed, 13 tests; fresh MySQL 8.4 Testcontainers migration/provisioning and persistence checks included.
- `mvn test` — passed, 66 tests, 0 failures, 0 errors, 0 skipped; included the 13 MySQL integration tests.
- `git diff --check` — passed.

## Integration blockers and next steps for Antigravity

1. Treat the **v2 API** as preferred for versioned employee/team/membership and settings workflows; account for noted v1 DTO/pagination differences.
2. Use v2 for paginated membership history; v1 deliberately preserves its unpaginated `items` response.
3. Configure password-reset throttle window and maxima if defaults are unsuitable. The IP limit is the only reset throttle that returns 429; email-level delivery suppression remains a generic 202 to avoid enumeration.
4. For published rosters, use immutable revision lineage and pass the source version ETag as `If-Match`; stale revisions receive 409.
5. Standby vacancy resolution is manager-controlled. A promoted Standby's original designation remains in immutable history; vacancy selection is manual and must be followed by publication of the draft revision.
6. Configure secure session cookies, CSRF bootstrap, same-origin deployment, DB principals, `ORGANIZATION_TIMEZONE`, shared `LOGIN_THROTTLE_HMAC_SECRET`, and mail before environment integration.

## Evidence files

- API contract: [`openapi.yaml`](./openapi.yaml)
- Security configuration: [`SecurityConfiguration.java`](../src/main/java/com/holidayroster/shared/config/SecurityConfiguration.java), [`AbsoluteSessionFilter.java`](../src/main/java/com/holidayroster/account/security/AbsoluteSessionFilter.java), [`LoginThrottleService.java`](../src/main/java/com/holidayroster/account/security/LoginThrottleService.java)
- Core controllers: `src/main/java/com/holidayroster/{account,organization,calendar,availability,roster,replacement,authorization,history,handover,notification,audit}/web/`
- Authorization source: [`OrganizationAuthorization.java`](../src/main/java/com/holidayroster/shared/security/OrganizationAuthorization.java), [`AccountUserDetailsService.java`](../src/main/java/com/holidayroster/account/security/AccountUserDetailsService.java)
- Permission/role seeds and corrections: [`V14__create_help_and_onboarding.sql`](../src/main/resources/db/migration/V14__create_help_and_onboarding.sql), [`V16__seed_approved_role_permissions.sql`](../src/main/resources/db/migration/V16__seed_approved_role_permissions.sql), [`V22__seed_remaining_backend_permissions.sql`](../src/main/resources/db/migration/V22__seed_remaining_backend_permissions.sql), [`V23__add_scoped_availability_grants_and_settings_version.sql`](../src/main/resources/db/migration/V23__add_scoped_availability_grants_and_settings_version.sql), [`V26__complete_role_permissions_and_reset_throttling.sql`](../src/main/resources/db/migration/V26__complete_role_permissions_and_reset_throttling.sql)
- Confirmed policy: [`ROSTER_CONFIRMED_BUSINESS_DECISIONS.md`](./ROSTER_CONFIRMED_BUSINESS_DECISIONS.md)
- Role/workflow baseline: [`03_ROLES_PERMISSIONS_AND_WORKFLOWS.md`](./03_ROLES_PERMISSIONS_AND_WORKFLOWS.md)
- Runtime settings: [`application.yaml`](../src/main/resources/application.yaml)
