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

@Component
public class NotificationDeliveryWorker {
    private static final long[] RETRY_DELAY_MINUTES = {1, 5, 30, 120, 720};
    private final NotificationOutboxRepository outbox;
    private final NotificationDeliveryRepository deliveries;
    private final Clock clock;
    private final EmailDeliveryService emailDelivery;

    public NotificationDeliveryWorker(NotificationOutboxRepository outbox,
            NotificationDeliveryRepository deliveries, Clock clock,
            EmailDeliveryService emailDelivery) {
        this.outbox = outbox;
        this.deliveries = deliveries;
        this.clock = clock;
        this.emailDelivery = emailDelivery;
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
