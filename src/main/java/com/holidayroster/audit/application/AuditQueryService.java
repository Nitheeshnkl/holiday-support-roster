package com.holidayroster.audit.application;

import com.holidayroster.audit.domain.AuditEvent;
import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditQueryService {
    private final AuditEventRepository events;
    private final OrganizationAuthorization authorization;
    private final UserAccountRepository accounts;
    private final EmployeeRepository employees;

    public AuditQueryService(AuditEventRepository events, OrganizationAuthorization authorization,
                             UserAccountRepository accounts, EmployeeRepository employees) {
        this.events = events;
        this.authorization = authorization;
        this.accounts = accounts;
        this.employees = employees;
    }

    @Transactional(readOnly = true)
    public Page<AuditEntry> list(LocalDate fromDate, LocalDate toDate, int page, int pageSize,
                                 Authentication actor) {
        if (!authorization.hasPermission(actor, "AUDIT.READ") || !authorization.isOrganizationScoped(actor)) {
            throw new AccessDeniedException("Organization-scoped audit permission is required.");
        }
        if (fromDate != null && toDate != null && toDate.isBefore(fromDate)) {
            throw new OrganizationService.OrganizationValidationException("toDate must be on or after fromDate.");
        }
        Page<AuditEvent> results = events.findByDateRange(fromDate, toDate, PageRequest.of(page, pageSize));
        return results.map(this::entry);
    }

    private AuditEntry entry(AuditEvent event) {
        String displayName = null;
        if (event.getActorUserAccountId() != null) {
            UserAccount account = accounts.findById(event.getActorUserAccountId()).orElse(null);
            if (account != null) {
                Employee employee = employees.findById(account.getEmployeeId()).orElse(null);
                displayName = employee == null ? null : employee.getDisplayName();
            }
        }
        return new AuditEntry(event.getId(), event.getActorUserAccountId(), displayName, event.getActorType(),
                event.getActionCode(), event.getTargetType(), event.getTargetId(), event.getReason(),
                event.getBeforeReference(), event.getAfterReference(), event.getOccurredAtUtc(),
                event.getCorrelationId());
    }

    public record AuditEntry(Long id, Long actorUserAccountId, String actorDisplayName, String actorType,
                             String action, String targetType, Long targetId, String reason,
                             String beforeReference, String afterReference,
                             java.time.LocalDateTime occurredAtUtc, String correlationId) { }
}
