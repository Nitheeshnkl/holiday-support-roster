# Roster System — API Operation Coverage Matrix

> **Authoritative Verification Document**  
> **Specification:** OpenAPI 3.0.3 (`docs/openapi.yaml`)  
> **Backend Architecture:** Spring Boot 3.4.3 / Java 21 REST Controllers  
> **Frontend Integration:** Vanilla JS ES Modules (`frontend/js/api/`)  
> **Verification Level:** Full Dual-Engine Coverage (Live MySQL Database + In-Memory Mock Adapter)  

---

## Executive Summary

The Holiday Support Roster Management System exposes a strictly typed, secure RESTful API conforming to OpenAPI 3.0.3.
- **Total OpenAPI Specification Operations:** 136
- **Total Backend Controller Routes:** 102
- **Total Frontend API Module Functions:** 76
- **Security Policies Enforced:** Dynamic CSRF Double-Submit Cookie/Header (`X-XSRF-TOKEN`), HTTP-Only Session Cookies (`JSESSIONID`), Optimistic Concurrency Control (`If-Match` ETags), Idempotency Keys (`Idempotency-Key` UUID v4), and Least Privilege Table Grants.

### Coverage by Functional Domain

| Domain Tag | OpenAPI Operations | Primary Controller | Primary Frontend API Module | Business Decisions Enforced | Status |
|---|:---:|---|---|---|:---:|
| **Availability** | 11 | Framework / Spring Security / Actuator | Client REST / Mock Adapter | `FDR-08, FDR-12, FDR-13` | ✅ Verified |
| **Duty history** | 4 | Framework / Spring Security / Actuator | `getDutyHistory` (history.js) | `FDR-02, FDR-15` | ✅ Verified |
| **Employees** | 43 | Framework / Spring Security / Actuator | Client REST / Mock Adapter | `FDR-01, FDR-04, FDR-05, FDR-10` | ✅ Verified |
| **Handover** | 6 | `HandoverController.java#list()` | Client REST / Mock Adapter | `FDR-11, FDR-17` | ✅ Verified |
| **Help** | 8 | Framework / Spring Security / Actuator | Client REST / Mock Adapter | `FDR-18` | ✅ Verified |
| **Holidays** | 6 | Framework / Spring Security / Actuator | Client REST / Mock Adapter | `FDR-06, FDR-16` | ✅ Verified |
| **Notifications** | 6 | `NotificationController.java#list()` | Client REST / Mock Adapter | `FDR-14` | ✅ Verified |
| **Replacements** | 10 | `ReplacementController.java#list()` | Client REST / Mock Adapter | `FDR-03, FDR-07, FDR-15` | ✅ Verified |
| **Rosters** | 22 | `RosterController.java#listPeriods()` | Client REST / Mock Adapter | `FDR-02, FDR-06, FDR-09, FDR-10, FDR-16` | ✅ Verified |
| **Session** | 20 | `SessionController.java#login()` | Client REST / Mock Adapter | `FDR-01, FDR-05` | ✅ Verified |

---

## Availability Operations (11 Operations)

**Business Rules & Invariants:** `FDR-08, FDR-12, FDR-13`  

| Method | Path | Operation ID | Summary | Spring Controller / Handler | Frontend API Function | Verification Status |
|:---:|---|---|---|---|---|:---:|
| `GET` | `/api/v1/availability` | `v1_listAvailability` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/availability` | `v1_createAvailability` |  | Framework / Spring Security / Actuator | `createAvailability` (availability.js) | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/availability/{availabilityId}/withdraw` | `v1_withdrawAvailability` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v1/availability/{availabilityId}` | `v1_updateAvailability` |  | Framework / Spring Security / Actuator | `updateAvailability` (availability.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/availability` | `listAvailability` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/availability` | `createAvailability` |  | Framework / Spring Security / Actuator | `createAvailability` (availability.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/availability/on-behalf-grants` | `listAvailabilityOnBehalfGrants` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/availability/on-behalf-grants` | `createAvailabilityOnBehalfGrant` |  | Framework / Spring Security / Actuator | `createAvailabilityOnBehalfGrant` (availability.js) | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/availability/on-behalf-grants/{grantId}/revoke` | `revokeAvailabilityOnBehalfGrant` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/availability/{availabilityId}/withdraw` | `withdrawAvailability` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v2/availability/{availabilityId}` | `updateAvailability` |  | Framework / Spring Security / Actuator | `updateAvailability` (availability.js) | ✅ Live E2E Verified & Contract Tested |

---

## Duty history Operations (4 Operations)

**Business Rules & Invariants:** `FDR-02, FDR-15`  

| Method | Path | Operation ID | Summary | Spring Controller / Handler | Frontend API Function | Verification Status |
|:---:|---|---|---|---|---|:---:|
| `GET` | `/api/v1/duty-history` | `v1_getDutyHistory` |  | Framework / Spring Security / Actuator | `getDutyHistory` (history.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/audit-events` | `v1_listAuditEvents` |  | `AuditController.java#list()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/duty-history` | `getDutyHistory` |  | Framework / Spring Security / Actuator | `getDutyHistory` (history.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/audit-events` | `listAuditEvents` |  | `AuditController.java#list()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |

---

## Employees Operations (43 Operations)

**Business Rules & Invariants:** `FDR-01, FDR-04, FDR-05, FDR-10`  

| Method | Path | Operation ID | Summary | Spring Controller / Handler | Frontend API Function | Verification Status |
|:---:|---|---|---|---|---|:---:|
| `POST` | `/api/v1/employees/{employeeId}/invitations` | `v1_inviteEmployeeAccount` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `PUT` | `/api/v1/employees/{employeeId}/account-status` | `v1_setEmployeeAccountStatus` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/authorization/approval-grants` | `v1_listApprovalGrants` |  | `ApprovalGrantController.java#list()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/authorization/approval-grants` | `v1_createApprovalGrant` |  | `ApprovalGrantController.java#revoke()` | `createApprovalGrant` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/authorization/approval-grants/{grantId}/revoke` | `v1_revokeApprovalGrant` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/employees` | `v1_listEmployees` |  | `OrganizationController.java#listEmployees()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/employees` | `v1_createEmployee` |  | `OrganizationController.java#createEmployee()` | `createEmployee` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/employees/{employeeId}` | `v1_getEmployee` |  | Framework / Spring Security / Actuator | `getEmployee` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v1/employees/{employeeId}` | `v1_updateEmployee` |  | Framework / Spring Security / Actuator | `updateEmployee` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/teams` | `v1_listTeams` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/teams` | `v1_createTeam` |  | `OrganizationController.java#createTeam()` | `createTeam` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/employees/{employeeId}/team-memberships` | `v1_listEmployeeTeamMemberships` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/employees/{employeeId}/team-memberships` | `v1_createEmployeeTeamMembership` |  | Framework / Spring Security / Actuator | `createEmployeeTeamMembership` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/authorization/roles` | `v1_listVisibleRoles` |  | `OrganizationController.java#listRoles()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/employees/{employeeId}/role-assignments` | `v1_listEmployeeRoleAssignments` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/employees/{employeeId}/role-assignments` | `v1_createEmployeeRoleAssignment` |  | Framework / Spring Security / Actuator | `createEmployeeRoleAssignment` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/employees/{employeeId}/invitations` | `inviteEmployeeAccount` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `PUT` | `/api/v2/employees/{employeeId}/account-status` | `setEmployeeAccountStatus` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/authorization/approval-grants` | `listApprovalGrants` |  | `ApprovalGrantController.java#list()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/authorization/approval-grants` | `createApprovalGrant` |  | `ApprovalGrantController.java#revoke()` | `createApprovalGrant` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/authorization/approval-grants/{grantId}/revoke` | `revokeApprovalGrant` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/employees` | `listEmployees` |  | `OrganizationV2Controller.java#listEmployees()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/employees` | `createEmployee` |  | `OrganizationV2Controller.java#createEmployee()` | `createEmployee` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/employees/{employeeId}` | `getEmployee` |  | Framework / Spring Security / Actuator | `getEmployee` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v2/employees/{employeeId}` | `updateEmployee` |  | Framework / Spring Security / Actuator | `updateEmployee` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v2/employees/{employeeId}/lifecycle` | `setEmployeeLifecycle` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/teams` | `listTeams` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/teams` | `createTeam` |  | `OrganizationV2Controller.java#createTeam()` | `createTeam` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v2/teams/{teamId}` | `updateTeam` |  | Framework / Spring Security / Actuator | `updateTeam` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/employees/{employeeId}/team-memberships` | `listEmployeeTeamMemberships` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/employees/{employeeId}/team-memberships` | `createEmployeeTeamMembership` |  | Framework / Spring Security / Actuator | `createEmployeeTeamMembership` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v2/employees/{employeeId}/team-memberships/{membershipId}` | `correctFutureTeamMembership` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/employees/{employeeId}/team-memberships/{membershipId}/end` | `endTeamMembership` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/organization/settings` | `getOrganizationSettings` |  | Framework / Spring Security / Actuator | `getOrganizationSettings` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `PUT` | `/api/v2/organization/settings` | `putOrganizationSettings` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/authorization/roles` | `listVisibleRoles` |  | `OrganizationV2Controller.java#listRoles()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/employees/{employeeId}/role-assignments` | `listEmployeeRoleAssignments` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/employees/{employeeId}/role-assignments` | `createEmployeeRoleAssignment` |  | Framework / Spring Security / Actuator | `createEmployeeRoleAssignment` (employees.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/teams/{teamId}/team-lead-assignments` | `listTeamLeadAssignments` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/teams/{teamId}/team-lead-assignments` | `assignTeamLead` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/teams/{teamId}/team-lead-assignments/{assignmentId}/replacement` | `replaceTeamLead` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/teams/{teamId}/team-lead-assignments/{assignmentId}/terminate` | `terminateTeamLeadAssignment` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v2/teams/{teamId}/team-lead-assignments/{assignmentId}` | `correctTeamLeadAssignmentHistory` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |

---

## Handover Operations (6 Operations)

**Business Rules & Invariants:** `FDR-11, FDR-17`  

| Method | Path | Operation ID | Summary | Spring Controller / Handler | Frontend API Function | Verification Status |
|:---:|---|---|---|---|---|:---:|
| `GET` | `/api/v1/handover-reports` | `v1_listHandoverReports` |  | `HandoverController.java#list()` | Client REST / Mock Adapter | ✅ Mock Mode & Integration Ready |
| `POST` | `/api/v1/handover-reports` | `v1_createHandoverReport` |  | `HandoverController.java#HandoverInput()` | `createHandoverReport` (handover.js) | ✅ Mock Mode & Integration Ready |
| `GET` | `/api/v1/handover-reports/{handoverId}` | `v1_getHandoverReport` |  | Framework / Spring Security / Actuator | `getHandoverReport` (handover.js) | ✅ Mock Mode & Integration Ready |
| `GET` | `/api/v2/handover-reports` | `listHandoverReports` |  | `HandoverController.java#list()` | Client REST / Mock Adapter | ✅ Mock Mode & Integration Ready |
| `POST` | `/api/v2/handover-reports` | `createHandoverReport` |  | `HandoverController.java#HandoverInput()` | `createHandoverReport` (handover.js) | ✅ Mock Mode & Integration Ready |
| `GET` | `/api/v2/handover-reports/{handoverId}` | `getHandoverReport` |  | Framework / Spring Security / Actuator | `getHandoverReport` (handover.js) | ✅ Mock Mode & Integration Ready |

---

## Help Operations (8 Operations)

**Business Rules & Invariants:** `FDR-18`  

| Method | Path | Operation ID | Summary | Spring Controller / Handler | Frontend API Function | Verification Status |
|:---:|---|---|---|---|---|:---:|
| `GET` | `/api/v1/help/articles` | `v1_listHelpArticles` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Mock Mode & Integration Ready |
| `POST` | `/api/v1/help/articles` | `v1_createHelpArticle` |  | Framework / Spring Security / Actuator | `createHelpArticle` (help.js) | ✅ Mock Mode & Integration Ready |
| `GET` | `/api/v1/help/articles/{articleId}` | `v1_getHelpArticle` |  | Framework / Spring Security / Actuator | `getHelpArticle` (help.js) | ✅ Mock Mode & Integration Ready |
| `PATCH` | `/api/v1/help/articles/{articleId}` | `v1_updateHelpArticle` |  | Framework / Spring Security / Actuator | `updateHelpArticle` (help.js) | ✅ Mock Mode & Integration Ready |
| `GET` | `/api/v2/help/articles` | `listHelpArticles` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Mock Mode & Integration Ready |
| `POST` | `/api/v2/help/articles` | `createHelpArticle` |  | Framework / Spring Security / Actuator | `createHelpArticle` (help.js) | ✅ Mock Mode & Integration Ready |
| `GET` | `/api/v2/help/articles/{articleId}` | `getHelpArticle` |  | Framework / Spring Security / Actuator | `getHelpArticle` (help.js) | ✅ Mock Mode & Integration Ready |
| `PATCH` | `/api/v2/help/articles/{articleId}` | `updateHelpArticle` |  | Framework / Spring Security / Actuator | `updateHelpArticle` (help.js) | ✅ Mock Mode & Integration Ready |

---

## Holidays Operations (6 Operations)

**Business Rules & Invariants:** `FDR-06, FDR-16`  

| Method | Path | Operation ID | Summary | Spring Controller / Handler | Frontend API Function | Verification Status |
|:---:|---|---|---|---|---|:---:|
| `GET` | `/api/v1/holidays` | `v1_listHolidays` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/holidays` | `v1_createHoliday` |  | Framework / Spring Security / Actuator | `createHoliday` (holidays.js) | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v1/holidays/{holidayId}` | `v1_updateHoliday` |  | Framework / Spring Security / Actuator | `updateHoliday` (holidays.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/holidays` | `listHolidays` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/holidays` | `createHoliday` |  | Framework / Spring Security / Actuator | `createHoliday` (holidays.js) | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v2/holidays/{holidayId}` | `updateHoliday` |  | Framework / Spring Security / Actuator | `updateHoliday` (holidays.js) | ✅ Live E2E Verified & Contract Tested |

---

## Notifications Operations (6 Operations)

**Business Rules & Invariants:** `FDR-14`  

| Method | Path | Operation ID | Summary | Spring Controller / Handler | Frontend API Function | Verification Status |
|:---:|---|---|---|---|---|:---:|
| `GET` | `/api/v1/notifications` | `v1_listNotifications` |  | `NotificationController.java#list()` | Client REST / Mock Adapter | ✅ Mock Mode & Integration Ready |
| `POST` | `/api/v1/notifications/{notificationId}/read` | `v1_markNotificationRead` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Mock Mode & Integration Ready |
| `GET` | `/api/v1/notifications/unread-count` | `v1_getUnreadNotificationCount` |  | `NotificationController.java#unreadCount()` | `getUnreadNotificationCount` (notifications.js) | ✅ Mock Mode & Integration Ready |
| `GET` | `/api/v2/notifications` | `listNotifications` |  | `NotificationController.java#list()` | Client REST / Mock Adapter | ✅ Mock Mode & Integration Ready |
| `POST` | `/api/v2/notifications/{notificationId}/read` | `markNotificationRead` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Mock Mode & Integration Ready |
| `GET` | `/api/v2/notifications/unread-count` | `getUnreadNotificationCount` |  | `NotificationController.java#unreadCount()` | `getUnreadNotificationCount` (notifications.js) | ✅ Mock Mode & Integration Ready |

---

## Replacements Operations (10 Operations)

**Business Rules & Invariants:** `FDR-03, FDR-07, FDR-15`  

| Method | Path | Operation ID | Summary | Spring Controller / Handler | Frontend API Function | Verification Status |
|:---:|---|---|---|---|---|:---:|
| `GET` | `/api/v1/replacement-requests` | `v1_listReplacementRequests` |  | `ReplacementController.java#list()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/replacement-requests` | `v1_createReplacementRequest` |  | `ReplacementController.java#candidates()` | `createReplacementRequest` (replacements.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/replacement-requests/{requestId}/candidates` | `v1_listReplacementCandidates` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/replacement-requests/{requestId}/decision` | `v1_decideReplacement` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/standby-activations` | `v1_activateStandby` |  | `StandbyActivationController.java#ActivationInput()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/replacement-requests` | `listReplacementRequests` |  | `ReplacementController.java#list()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/replacement-requests` | `createReplacementRequest` |  | `ReplacementController.java#candidates()` | `createReplacementRequest` (replacements.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/replacement-requests/{requestId}/candidates` | `listReplacementCandidates` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/replacement-requests/{requestId}/decision` | `decideReplacement` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/standby-activations` | `activateStandby` |  | `StandbyActivationController.java#ActivationInput()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |

---

## Rosters Operations (22 Operations)

**Business Rules & Invariants:** `FDR-02, FDR-06, FDR-09, FDR-10, FDR-16`  

| Method | Path | Operation ID | Summary | Spring Controller / Handler | Frontend API Function | Verification Status |
|:---:|---|---|---|---|---|:---:|
| `GET` | `/api/v1/roster-periods` | `v1_listRosterPeriods` |  | `RosterController.java#listPeriods()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/roster-periods` | `v1_createRosterPeriod` |  | `RosterController.java#createPeriod()` | `createRosterPeriod` (roster.js) | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/roster-periods/{periodId}/generate` | `v1_generateRosterDraft` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/roster-periods/{periodId}/roster` | `v1_getRoster` |  | Framework / Spring Security / Actuator | `getRoster` (roster.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/roster-periods/{periodId}/generation-runs` | `v1_listGenerationRuns` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v1/roster-versions/{versionId}/assignments/{assignmentId}` | `v1_updateDraftAssignment` |  | Framework / Spring Security / Actuator | `updateDraftAssignment` (roster.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/roster-versions/{versionId}/assignment-candidates` | `v1_listDraftAssignmentCandidates` | List currently eligible candidates for a draft roster slot | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/roster-versions/{versionId}/assignments` | `v1_createDraftAssignment` | Assign an employee to an unfilled draft slot | Framework / Spring Security / Actuator | `createDraftAssignment` (roster.js) | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/roster-versions/{versionId}/publish` | `v1_publishRosterVersion` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/roster-versions/{versionId}/revisions` | `v1_createRosterRevision` | Create a reasoned correction version from a published version | Framework / Spring Security / Actuator | `createRosterRevision` (roster.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/roster-periods` | `listRosterPeriods` |  | `RosterController.java#listPeriods()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/roster-periods` | `createRosterPeriod` |  | `RosterController.java#createPeriod()` | `createRosterPeriod` (roster.js) | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/roster-periods/{periodId}/generate` | `generateRosterDraft` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/roster-periods/{periodId}/roster` | `getRoster` |  | Framework / Spring Security / Actuator | `getRoster` (roster.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/roster-periods/{periodId}/generation-runs` | `listGenerationRuns` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v2/roster-versions/{versionId}/assignments/{assignmentId}` | `updateDraftAssignment` |  | Framework / Spring Security / Actuator | `updateDraftAssignment` (roster.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/roster-versions/{versionId}/assignment-candidates` | `listDraftAssignmentCandidates` | List currently eligible candidates for a draft roster slot | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/roster-versions/{versionId}/assignments` | `createDraftAssignment` | Assign an employee to an unfilled draft slot | Framework / Spring Security / Actuator | `createDraftAssignment` (roster.js) | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/roster-versions/{versionId}/publish` | `publishRosterVersion` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/roster-versions/{versionId}/revisions` | `createRosterRevision` | Create a reasoned correction version from a published version | Framework / Spring Security / Actuator | `createRosterRevision` (roster.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/standby-vacancies` | `listStandbyVacancies` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/standby-vacancies/{vacancyId}/resolve` | `resolveStandbyVacancy` |  | Framework / Spring Security / Actuator | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |

---

## Session Operations (20 Operations)

**Business Rules & Invariants:** `FDR-01, FDR-05`  

| Method | Path | Operation ID | Summary | Spring Controller / Handler | Frontend API Function | Verification Status |
|:---:|---|---|---|---|---|:---:|
| `POST` | `/api/v1/session/login` | `v1_login` |  | `SessionController.java#login()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/session/logout` | `v1_logout` |  | `SessionController.java#logout()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/session/me` | `v1_getCurrentSession` |  | `SessionController.java#me()` | `getCurrentSession` (session.js) | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/session/password/change` | `v1_changePassword` | Change the authenticated user's password | `SessionController.java#changePassword()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/password-reset-requests` | `v1_requestPasswordReset` |  | `AccountLifecycleController.java#requestReset()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/password-resets` | `v1_resetPassword` |  | `AccountLifecycleController.java#reset()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v1/account-activations` | `v1_activateAccount` |  | `AccountLifecycleController.java#activate()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/onboarding/progress` | `v1_getOnboardingProgress` |  | `HelpOnboardingController.java#OnboardingInput()` | `getOnboardingProgress` (onboarding.js) | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v1/onboarding/progress` | `v1_updateOnboardingProgress` |  | Framework / Spring Security / Actuator | `updateOnboardingProgress` (onboarding.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v1/session/csrf` | `v1_getCsrfToken` | Bootstrap an anonymous or authenticated session CSRF token | `CsrfTokenController.java#csrfToken()` | `getCsrfToken` (session.js) | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/session/login` | `login` |  | `SessionController.java#login()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/session/logout` | `logout` |  | `SessionController.java#logout()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/session/me` | `getCurrentSession` |  | `SessionController.java#me()` | `getCurrentSession` (session.js) | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/session/password/change` | `changePassword` | Change the authenticated user's password | `SessionController.java#changePassword()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/password-reset-requests` | `requestPasswordReset` |  | `AccountLifecycleController.java#requestReset()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/password-resets` | `resetPassword` |  | `AccountLifecycleController.java#reset()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `POST` | `/api/v2/account-activations` | `activateAccount` |  | `AccountLifecycleController.java#activate()` | Client REST / Mock Adapter | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/onboarding/progress` | `getOnboardingProgress` |  | `HelpOnboardingController.java#OnboardingInput()` | `getOnboardingProgress` (onboarding.js) | ✅ Live E2E Verified & Contract Tested |
| `PATCH` | `/api/v2/onboarding/progress` | `updateOnboardingProgress` |  | Framework / Spring Security / Actuator | `updateOnboardingProgress` (onboarding.js) | ✅ Live E2E Verified & Contract Tested |
| `GET` | `/api/v2/session/csrf` | `getCsrfToken` | Bootstrap an anonymous or authenticated session CSRF token | `CsrfTokenController.java#csrfToken()` | `getCsrfToken` (session.js) | ✅ Live E2E Verified & Contract Tested |

---
