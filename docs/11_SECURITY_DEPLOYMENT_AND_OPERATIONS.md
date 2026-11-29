# 11 — Security, Deployment, and Operations

| Field | Value |
|---|---|
| Document ID | ROSTER-OPS-011 |
| Version | 1.0 |
| Date | 27 November 2026 |
| Status | Finalized baseline; hosting/provider configuration external |
| Authority | Decision Register v1.1 FDR-12..17; Architecture and Backend specs |

## 1. Security baseline

- Spring Security username/email plus password; BCrypt cost 12; minimum 12 characters and maximum 72 UTF-8 bytes.
- Same-origin session cookie: HttpOnly, Secure in deployed environments, SameSite=Lax; rotate session ID at login; 30-minute idle and 12-hour absolute expiry; CSRF protection on every mutation.
- Generic authentication/reset responses; apply HMAC-keyed, database-backed account and source-IP attempt/failure limits shared across application instances. Failed attempts use capped exponential delay; after 10 consecutive account failures, apply a temporary 15-minute lock. Successful authentication, activation, and password recovery clear account failure state. No permanent lockout is used.
- Enforce a 12-hour absolute session lifetime from authentication time, independent of the 30-minute idle timeout. Activity does not extend the absolute lifetime; the first request at or after the boundary invalidates the session and requires authentication again.
- Invitation tokens expire after 24 hours; reset tokens after 30 minutes; random, single-use, hashed at rest, and excluded from logs.
- Enforce role, permission, resource scope, current state and recusal on the server. Keep three roles only; approval authority is a separate scoped grant.
- Jakarta Validation and allowlisted DTOs; parameterized persistence; output encoding/sanitization for help and handover; strict same-origin CORS; CSP, HSTS/TLS and standard security headers.
- Secrets are environment-injected or held in a secret manager; no secret in source, image, logs or browser storage. Minimize PII and restrict approval reasons, availability notes and handover content.
- Audit events are append-only to application roles, with narrowly controlled database operator access. Capture actor, time, action, target, reason, correlation ID and before/after references.

## 2. Environments and deployment

Maintain isolated development, test and production MySQL databases and credentials. The deployment artifact is immutable and environment-neutral; inject base URL, timezone, database, mail and secret configuration at runtime. Require TLS at the public/internal ingress and same-origin application/API hosting. No hosting vendor or production URL is selected.

Startup applies Flyway versioned migrations in order and fails on schema drift. Back up before each production migration. Migrations are forward-only; repair through a corrective migration. Application rollback is allowed only when the prior artifact is schema-compatible; otherwise roll forward.

Login-throttle defaults are configurable: five-minute bucket window, at most 30 attempts per account and 120 per source IP per window, 250 ms initial exponential failure delay capped at 30 seconds, 15-minute lock after 10 consecutive account failures, and a 60-second temporary block when an attempt limit is exceeded. These account/IP volume limits are conservative operational defaults because the decision register specifies progressive delay, per-account/IP limits and the 10-failure lock, but not exact bucket thresholds or backoff intervals. Set a random `LOGIN_THROTTLE_HMAC_SECRET` of at least 32 bytes and share it across application instances. Only HMACs of account identifiers and source addresses are stored. The service uses the servlet connection's `remoteAddr`; do not trust caller-supplied forwarding headers. Restrict direct app access to the trusted ingress, and configure proxy-aware address forwarding only when the ingress overwrites those headers.

Password-reset requests use the same HMAC secret and persistent throttle table. Defaults are 3 attempts per normalized email and 20 per source IP in a configurable 15-minute window (`PASSWORD_RESET_THROTTLE_WINDOW_SECONDS`, `PASSWORD_RESET_THROTTLE_EMAIL_MAX_ATTEMPTS`, and `PASSWORD_RESET_THROTTLE_IP_MAX_ATTEMPTS`). Email-level suppression still returns the same empty `202` for known and unknown accounts; only the source-IP limit returns `429`, before account lookup. A successful reset clears the email delivery window. Protect and correctly configure trusted ingress because the source IP comes from the servlet connection.

## 3. Notifications and operational monitoring

Create transactional outbox intents after business commit. In-app is the durable user-facing channel. Email uses provider-neutral Spring Mail/SMTP configuration for invitation, reset, replacement requests/decisions, staffing gaps, and publication. Deduplicate by business event, recipient and channel. Retry at 1m, 5m, 30m, 2h and 12h; after five failures mark failed, retain intent, create an operations alert, and allow an authorized retry. Delivery failure never rolls back business state.

Log structured JSON with correlation IDs and no credentials/tokens. Expose liveness/readiness without sensitive details. Monitor application, DB, SMTP, outbox backlog, generation/publication failures, unresolved staffing gaps, authentication throttling and backup status.

Inject mail settings as `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, and `SPRING_MAIL_PASSWORD`; inject sender and public application URL as `APP_MAIL_FROM` and `APP_PUBLIC_BASE_URL`. Do not store SMTP credentials or environment-specific URLs in source.

## 4. Backup, restore, incident handling

Nightly encrypted database backup with 30-day retention; quarterly restore drill and evidence. Operations owner is designated by the customer. On suspected compromise, revoke affected sessions/grants, preserve audit/log evidence, rotate credentials, restore only from verified backup, and use corrective forward migrations. Recovery targets (RPO/RTO) must be set by the customer before production; they are not fabricated here.

## 5. External deployment inputs

Required before live deployment: hosting/network/TLS, secret store, `LOGIN_THROTTLE_HMAC_SECRET`, SMTP provider credentials, `ORGANIZATION_TIMEZONE` as a valid IANA timezone until the authorized administrator initializes `organisation_setting`, initial users/teams/approver and publisher appointments, environment-specific base URL, named operations owner, and customer-approved RPO/RTO. The environment timezone is used only before the persisted organization setting exists; business-date operations fail closed when neither source is configured. These are deployment dependencies; they do not leave a product-policy decision open.
