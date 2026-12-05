# Holiday Support Roster — Email & Notification Catalog

**Source Files:**
- `src/main/java/com/holidayroster/notification/application/EmailDeliveryService.java`
- `src/main/java/com/holidayroster/notification/application/NotificationDeliveryWorker.java`
- `src/main/java/com/holidayroster/notification/application/NotificationService.java`
- `src/main/java/com/holidayroster/notification/domain/NotificationOutbox.java`
- `src/main/java/com/holidayroster/notification/domain/NotificationDelivery.java`
- `src/main/resources/application.yaml`

---

## 1. Implemented Email & In-App Notification Events

| Event (`event_type`) | When Sent / Enqueued | Recipient Resolution | Channel(s) | Purpose | Trigger Method |
|---|---|---|---|---|---|
| **`ACCOUNT_INVITATION`** | After admin invites a `PENDING` account | Individual `account.getEmail()` (`recipientUserAccountId = null`) | Email only | Deliver account activation link (`/activate?token=...`) with expiry window | `AccountLifecycleService.invite` |
| **`PASSWORD_RESET`** | When password reset is requested for an existing account (requires `app.public-base-url`) | Individual `account.getEmail()` (`recipientUserAccountId = null`) | Email only | Deliver 30-minute password reset link (`/reset-password?token=...`) | `AccountLifecycleService.requestPasswordReset` |
| **`ASSIGNMENT_REMINDER`** | Hourly `@Scheduled` scan (`app.notification.reminder-poll-delay-ms`, default `3600000` ms) for `PUBLISHED` assignments where `holiday_date = UTC today + 2 days` and `account_status = ACTIVE` | Assigned employee's `UserAccount` (`id` + `email`) | In-app + Email | Remind employee 2 days before scheduled holiday duty | `NotificationDeliveryWorker.enqueueTwoDayAssignmentReminders` |
| **`ROSTER_PUBLISHED`** | Upon publishing a `RosterVersion` (including reconciliation & revision publication) | Each assigned employee's `UserAccount` (`id` + `email`) | In-app + Email | Inform employee of published holiday assignment | `RosterService.notifyPublishedAssignments` |
| **`ROSTER_ASSIGNMENT_CANCELLED`** | Upon publishing a roster revision that cancels a prior assignment | Affected employee's `UserAccount` (`id` + `email`) | In-app + Email | Inform employee that their assignment was cancelled in a published revision | `RosterService.notifyPublishedAssignments` |
| **`REPLACEMENT_REQUESTED`** | When an employee submits a replacement request | (1) Requesting employee (`id` + `email`); (2) Each in-scope approver (`id` + `email`) | In-app + Email | Confirm request submission and notify authorized Manager(s) for decision | `ReplacementService.create` / `notifyApprovers` |
| **`REPLACEMENT_APPROVED`** | When a Manager approves a replacement request | Selected replacement / promoted Standby employee (`id` + `email`) | In-app + Email | Notify replacement employee of their newly assigned `PRIMARY` duty | `ReplacementService.decide` |
| **`REPLACEMENT_<DECISION>`** | When a Manager approves or rejects a replacement request (`REPLACEMENT_APPROVED` / `REPLACEMENT_REJECTED`) | Requesting employee (`id` + `email`) | In-app + Email | Inform requester of decision and decision note | `ReplacementService.decide` |
| **`REPLACEMENT_ESCALATION`** | When a replacement request has no unconflicted approver | `recipientUserAccountId = null`, `recipientAddressSnapshot = null` | Outbox record only (`RECIPIENT_ADDRESS_MISSING` in worker) | Internal escalation marker in `notification_outbox` | `ReplacementService.create` |
| **`REPLACEMENT_STAFFING_GAP`** | When a replacement request has no eligible/available candidate (`UNRESOLVED_STAFFING_GAP`) | `recipientUserAccountId = null`, `recipientAddressSnapshot = null` | Outbox record only (`RECIPIENT_ADDRESS_MISSING` in worker) | Internal staffing-gap marker in `notification_outbox` | `ReplacementService.create` |

*Note:* Availability submission and availability approval/rejection (`AvailabilityService`) do **not** currently enqueue email or `notification_outbox` events.

---

## 2. Architecture, Delivery & Failure Handling

- **Transactional Outbox (`notification_outbox`):** All events are persisted transactionally in `notification_outbox` before any SMTP call occurs. An outbox row means the notification was queued — **not** that an email was delivered.
- **In-App vs Email Separation:**
  - **In-App Notifications (`GET /api/v2/notifications`):** Query `notification_outbox` directly by `recipientUserAccountId == authenticatedUser.id`. Available immediately even when SMTP is disabled.
  - **Email Delivery (`NotificationDeliveryWorker.processPending`):** Runs via `@Scheduled(fixedDelayString = "${app.notification.poll-delay-ms:60000}")` (synchronous polling worker; no `@EnableAsync`), claiming `PENDING` rows atomically and invoking `EmailDeliveryService.send(to, subject, body)` with `SimpleMailMessage` (plain text, no external template engine).
- **Deduplication:** `notification_outbox.event_key` has a `UNIQUE` constraint (e.g. `roster-v{versionId}-assignment-{assignmentId}-{event}`, `assignment-reminder-{holidayId}-employee-account-{accountId}-{date}`).
- **Retries & Audit Trail (`notification_delivery`):**
  - Each attempt appends a row to `notification_delivery` (`SENT` or `FAILED` with `failure_code`: `RECIPIENT_ADDRESS_MISSING`, `EMAIL_UNCONFIGURED`, `SMTP_FAILURE`).
  - Missing recipient address immediately marks the outbox row `FAILED` without retry.
  - `EMAIL_UNCONFIGURED` and `SMTP_FAILURE` retry up to 5 times with backoff delays of **1m, 5m, 30m, 2h, and 12h** (`RETRY_DELAY_MINUTES = {1, 5, 30, 120, 720}`), then mark `FAILED` after attempt 6.

---

## 3. Required Environment Variables for SMTP

Configured in `src/main/resources/application.yaml` (`spring.mail.*`, `app.mail.*`, `app.public-base-url`):

- `EMAIL_HOST` (or `SPRING_MAIL_HOST`) — **Required** (if blank, `JavaMailSender` is unconfigured and `EmailDeliveryService` throws `EmailDeliveryUnavailableException`)
- `EMAIL_PORT` (default `587`)
- `EMAIL_USERNAME` / `EMAIL_PASSWORD`
- `EMAIL_FROM` (falls back to `SPRING_MAIL_USERNAME`; **Required** non-blank)
- `EMAIL_FROM_NAME` (default `Holiday Roster`)
- `EMAIL_PROVIDER` (`smtp` or `mailtrap`, default `smtp`)
- `EMAIL_SMTP_AUTH` (default `true`), `EMAIL_SECURE` (`starttls.enable`, default `false`)
- `APP_PUBLIC_BASE_URL` (default `http://localhost:4174`, used for invitation/reset links)
