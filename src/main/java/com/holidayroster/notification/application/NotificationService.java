package com.holidayroster.notification.application;

import com.holidayroster.notification.domain.NotificationOutbox;
import com.holidayroster.notification.infrastructure.NotificationOutboxRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private final NotificationOutboxRepository notifications;
    private final UserAccountRepository accounts;
    private final Clock clock;

    public NotificationService(NotificationOutboxRepository notifications,
                               UserAccountRepository accounts, Clock clock) {
        this.notifications = notifications;
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<NotificationOutbox> list(int page, int pageSize, Authentication authentication) {
        UserAccount account = account(authentication);
        return notifications.findByRecipientUserAccountIdOrderByCreatedAtUtcDesc(
                account.getId(), PageRequest.of(page, pageSize));
    }

    @Transactional(readOnly = true)
    public long unreadCount(Authentication authentication) {
        return notifications.countByRecipientUserAccountIdAndReadAtUtcIsNull(account(authentication).getId());
    }

    @Transactional
    public void markRead(long notificationId, Authentication authentication) {
        UserAccount account = account(authentication);
        NotificationOutbox notification = notifications.findById(notificationId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Notification not found."));
        if (!account.getId().equals(notification.getRecipientUserAccountId())) {
            throw new OrganizationService.OrganizationNotFound("Notification not found.");
        }
        if (notification.getReadAtUtc() == null) {
            notifications.markRead(notificationId, account.getId(),
                    LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
        }
    }

    private UserAccount account(Authentication authentication) {
        return accounts.findByUsernameIgnoreCase(authentication.getName())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Authenticated account not found."));
    }
}
