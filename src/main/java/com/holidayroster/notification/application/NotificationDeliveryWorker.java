package com.holidayroster.notification.application;

import com.holidayroster.notification.domain.NotificationOutbox;
import com.holidayroster.notification.infrastructure.NotificationDeliveryRepository;
import com.holidayroster.notification.infrastructure.NotificationOutboxRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.mail.MailException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;

@Component
public class NotificationDeliveryWorker {
    private static final long[] RETRY_DELAY_MINUTES = {1, 5, 30, 120, 720};
    private final NotificationOutboxRepository outbox;
    private final NotificationDeliveryRepository deliveries;
    private final Clock clock;
    private final EmailDeliveryService emailDelivery;
    private final JdbcTemplate jdbc;

    public NotificationDeliveryWorker(NotificationOutboxRepository outbox,
            NotificationDeliveryRepository deliveries, Clock clock,
            EmailDeliveryService emailDelivery, JdbcTemplate jdbc) {
        this.outbox = outbox;
        this.deliveries = deliveries;
        this.clock = clock;
        this.emailDelivery = emailDelivery;
        this.jdbc = jdbc;
    }

    @Scheduled(fixedDelayString = "${app.notification.reminder-poll-delay-ms:3600000}")
    @Transactional
    public void enqueueTwoDayAssignmentReminders() {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        java.time.LocalDate targetDate = java.time.LocalDate.ofInstant(clock.instant(), java.time.ZoneOffset.UTC).plusDays(2);
        jdbc.query("""
                select distinct h.id holiday_id, h.holiday_name holiday_name, h.holiday_date,
                       ua.id recipient_account_id, ua.email
                from assignment a
                join roster_slot s on s.id = a.roster_slot_id
                join roster_version v on v.id = a.roster_version_id
                join holiday h on h.id = a.holiday_id
                join employee e on e.id = a.employee_id
                join user_account ua on ua.employee_id = e.id
                where v.version_status = 'PUBLISHED'
                  and a.assignment_status = 'PUBLISHED'
                  and h.holiday_date = ?
                  and ua.account_status = 'ACTIVE'
                """, (rs) -> {
            long holidayId = rs.getLong("holiday_id");
            long accountId = rs.getLong("recipient_account_id");
            String email = rs.getString("email");
            String holidayName = rs.getString("holiday_name");
            java.sql.Date sqlDate = rs.getDate("holiday_date");
            String eventKey = "assignment-reminder-" + holidayId + "-employee-account-" + accountId
                    + "-" + sqlDate;
            if (outbox.findByEventKey(eventKey).isPresent()) return;
            outbox.append(eventKey, "ASSIGNMENT_REMINDER", "ASSIGNMENT", holidayId,
                    accountId, null, email,
                    "Holiday duty reminder",
                    "Reminder: " + holidayName + " is assigned to you on " + sqlDate
                            + ". Please review your assignment.",
                    "PENDING", (short) 0, now, now, now);
        }, java.sql.Date.valueOf(targetDate));
    }

    @Scheduled(fixedDelayString = "${app.notification.poll-delay-ms:60000}")
    @Transactional
    public void processPending() {
        List<NotificationOutbox> pending = outbox
                .findByDeliveryStatusOrderByNextAttemptAtUtcAscIdAsc("PENDING");
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        for (NotificationOutbox notification : pending) {
            if (notification.getNextAttemptAtUtc() != null
                    && notification.getNextAttemptAtUtc().isAfter(now)) continue;
            if (outbox.claimForDelivery(notification.getId(), now) != 1) continue;
            short attempt = (short) (notification.getAttemptCount() + 1);
            if (notification.getRecipientAddressSnapshot() == null
                    || notification.getRecipientAddressSnapshot().isBlank()) {
                deliveries.append(notification.getId(), "EMAIL", attempt, "FAILED",
                        null, now, "RECIPIENT_ADDRESS_MISSING",
                        "No recipient email address was captured.", now);
                outbox.updateDelivery(notification.getId(), "FAILED", attempt, null, now);
                continue;
            }
            try {
                emailDelivery.send(notification.getRecipientAddressSnapshot(),
                        notification.getTemplateCode(), notification.getPayloadText());
                deliveries.append(notification.getId(), "EMAIL", attempt, "SENT",
                        null, now, null, null, now);
                outbox.updateDelivery(notification.getId(), "DELIVERED", attempt, null, now);
            } catch (EmailDeliveryService.EmailDeliveryUnavailableException exception) {
                recordFailure(notification, attempt, now, "EMAIL_UNCONFIGURED");
            } catch (MailException exception) {
                recordFailure(notification, attempt, now, "SMTP_FAILURE");
            }
        }
    }

    private void recordFailure(NotificationOutbox notification, short attempt,
            LocalDateTime now, String failureCode) {
        boolean retriesRemain = attempt <= RETRY_DELAY_MINUTES.length;
        LocalDateTime nextAttempt = retriesRemain
                ? now.plusMinutes(RETRY_DELAY_MINUTES[attempt - 1]) : null;
        deliveries.append(notification.getId(), "EMAIL", attempt, "FAILED", null, now,
                failureCode, "Email delivery failed.", now);
        outbox.updateDelivery(notification.getId(),
                retriesRemain ? "PENDING" : "FAILED", attempt, nextAttempt, now);
    }
}
