package com.holidayroster.notification.web;

import com.holidayroster.notification.application.NotificationService;
import com.holidayroster.notification.domain.NotificationOutbox;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
public class NotificationController {
    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping({"/api/v1/notifications", "/api/v2/notifications"})
    public NotificationList list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                 @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
                                 Authentication authentication) {
        Page<NotificationOutbox> results = service.list(page, pageSize, authentication);
        return new NotificationList(results.getContent().stream().map(NotificationView::from).toList(),
                PageMeta.from(results));
    }

    @PostMapping({"/api/v1/notifications/{notificationId}/read", "/api/v2/notifications/{notificationId}/read"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@PathVariable long notificationId, Authentication authentication) {
        service.markRead(notificationId, authentication);
    }

    @GetMapping({"/api/v1/notifications/unread-count", "/api/v2/notifications/unread-count"})
    public UnreadCount unreadCount(Authentication authentication) {
        return new UnreadCount(service.unreadCount(authentication));
    }

    public record NotificationList(List<NotificationView> items, PageMeta page) { }
    public record NotificationView(Long id, String eventType, String title, String message,
                                   LocalDateTime createdAtUtc, LocalDateTime readAtUtc,
                                   String targetType, Long targetId) {
        static NotificationView from(NotificationOutbox notification) {
            return new NotificationView(notification.getId(), notification.getEventType(),
                    notification.getTemplateCode(), notification.getPayloadText(),
                    notification.getCreatedAtUtc(), notification.getReadAtUtc(),
                    notification.getAggregateType(), notification.getAggregateId());
        }
    }
    public record UnreadCount(long count) { }
    public record PageMeta(int number, int size, long totalElements, int totalPages) {
        static PageMeta from(Page<?> page) {
            return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }
}
