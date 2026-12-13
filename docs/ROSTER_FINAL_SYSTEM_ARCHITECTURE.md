# Holiday Support Roster — Final System Architecture

**Version:** `0.1.0-SNAPSHOT` (`main`)  
**Runtime Stack:** Java 26 + Spring Boot 4.2.0 + MySQL 9.7 (Flyway `V1`–`V31`) + ES6+ Vanilla SPA

---

## 1. High-Level Architecture

```mermaid
flowchart LR
    Browser["Browser SPA (ES6+ on :4174)"] -->|HTTPS / Same-Origin Proxy /api| Tomcat["Spring Boot 4.2.0 (:8080)"]
    Tomcat --> Security["Spring Security (Session Cookie + CSRF + AbsoluteSessionFilter + LoginThrottleService)"]
    Security --> Controllers["REST Controllers (/api/v2 + legacy /api/v1 aliases)"]
    Controllers --> Services["Domain Services (Organization, Calendar, Roster, Availability, Replacement, Handover, Notification, Audit)"]
    Services --> Engine["SchedulingOrchestrator & RosterService.Allocator (Deterministic Branch-and-Bound)"]
    Services --> JPA["Spring Data JPA / JdbcTemplate (UTC)"]
    JPA --> MySQL[("MySQL holiday_roster_dev (47 Tables, Flyway V1–V31)")]
    Worker["NotificationDeliveryWorker (@Scheduled)"] --> Outbox["notification_outbox -> EmailDeliveryService (SMTP)"]
```

---

## 2. Architectural Principles Preserved

1. **Modular Monolith:** Clean package separation by domain (`account`, `organization`, `calendar`, `roster`, `availability`, `replacement`, `authorization`, `handover`, `history`, `notification`, `audit`, `shared`).
2. **Server-Side Authority:** All eligibility, `ADMIN`/`MANAGER` exclusion, team membership intervals, period overlap checks, and RBAC scopes are enforced on the backend; the frontend mirrors visibility without holding authority.
3. **Deterministic & Auditable Scheduling:** Identical roster inputs produce identical assignments (`input_fingerprint_sha256` + `SHA-256` tie-break), with per-assignment explanations persisted in `assignment_decision_explanation` (`V31`).
4. **Immutable Published History:** Published `RosterVersion` rows and `assignment` records are never silently overwritten; revisions supersede prior versions and `audit_event` records every state transition.
5. **Transactional Outbox:** Email delivery failures never roll back roster publication or replacement approval; retries occur asynchronously via `NotificationDeliveryWorker`.

---

## 3. API Compatibility (`/api/v2` & Legacy `/api/v1`)

- All frontend API modules (`frontend/js/api/*.js`) target `/api/v2/*` (including the aligned `/api/v2/holidays/import-template` link in `holidays-pages.js`).
- Backend controllers retain `/api/v1/*` dual mappings and `OrganizationController` (`/api/v1/employees`, `/api/v1/teams`, etc.) for backward compatibility with any external integration scripts until retired via a scheduled deprecation window.

---

## 4. SOP 5 (Scheduling) & SOP 11 (Retention) Design Decisions

- **SOP 5 (`NotificationDeliveryWorker`):** Retained as `@Scheduled` with externalized `app.notification.poll-delay-ms` and `app.notification.reminder-poll-delay-ms`. If organizational IT standardizes on external **n8n** orchestration later, expose a dedicated `POST /api/v2/internal/notifications/dispatch` endpoint protected by service auth and set `app.notification.worker-enabled=false` — no rewrite required.
- **SOP 11 (Retention Proposal — Requires IT Approval):** Never purge `roster_period`, `roster_version`, `assignment`, `assignment_change`, `replacement_request`, or `audit_event`. Operational tables `notification_delivery` (after `180` days) and expired `login_throttle_bucket` rows (after `30` days) are safe candidates for scheduled archival/cleanup once approved by IT Operations.
