package com.holidayroster.availability.application;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.availability.domain.AvailabilityRecord;
import com.holidayroster.availability.infrastructure.AvailabilityRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import com.holidayroster.roster.application.SchedulingOrchestrator;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;

@Service
public class AvailabilityService {
    private final AvailabilityRepository records;
    private final UserAccountRepository accounts;
    private final AuditEventRepository audit;
    private final AvailabilityGrantService grants;
    private final OrganizationAuthorization authorization;
    private final Clock clock;
    private final SchedulingOrchestrator scheduling;

    @Autowired
    public AvailabilityService(AvailabilityRepository records, UserAccountRepository accounts,
            AuditEventRepository audit, AvailabilityGrantService grants,
            OrganizationAuthorization authorization, Clock clock, SchedulingOrchestrator scheduling) {
        this.records = records;
        this.accounts = accounts;
        this.audit = audit;
        this.grants = grants;
        this.authorization = authorization;
        this.clock = clock;
        this.scheduling = scheduling;
    }

    public AvailabilityService(AvailabilityRepository records, UserAccountRepository accounts,
            AuditEventRepository audit, AvailabilityGrantService grants,
            OrganizationAuthorization authorization, Clock clock) {
        this(records, accounts, audit, grants, authorization, clock, null);
    }

    @Transactional(readOnly = true)
    public Page<AvailabilityRecord> list(Long requestedEmployeeId, LocalDate from, LocalDate to,
            int page, int size, Authentication actor) {
        Long ownEmployeeId = authorization.ownEmployeeId(actor);
        Long employeeId = requestedEmployeeId == null ? ownEmployeeId : requestedEmployeeId;
        if (employeeId == null) throw new AccessDeniedException("Availability scope is not granted.");
        boolean readingOwn = employeeId.equals(ownEmployeeId);
        boolean canRead = authorization.hasPermission(actor, "AVAILABILITY.READ")
                || (readingOwn && authorization.hasPermission(actor, "AVAILABILITY.MANAGE_OWN"));
        if (!canRead) {
            throw new AccessDeniedException("Availability read permission is required.");
        }
        boolean teamScopeOnly = !employeeId.equals(ownEmployeeId)
                && !authorization.isOrganizationScoped(actor);
        Set<Long> teamIds = Set.of();
        if (teamScopeOnly) {
            if (!authorization.hasPermission(actor, "AVAILABILITY.READ")) {
                throw new AccessDeniedException("Availability scope is not granted.");
            }
            teamIds = authorization.teamScopes(actor);
            if (teamIds.isEmpty()) throw new OrganizationService.OrganizationNotFound("Availability not found.");
        }
        if (from != null && to != null && to.isBefore(from)) {
            throw new OrganizationService.OrganizationValidationException("toDate must be on or after fromDate.");
        }
        return teamScopeOnly
                ? records.findVisibleWithinTeams(employeeId, teamIds, to, from,
                        PageRequest.of(page, size))
                : records.findForEmployee(employeeId, to, from, PageRequest.of(page, size));
    }

    @Transactional
    public AvailabilityRecord create(Long requestedEmployeeId, AvailabilityRecord.Type type,
            LocalDate start, LocalDate end, String reason, String note, Authentication actor) {
        Long employeeId = requestedEmployeeId == null
                ? requireOwnEmployee(actor) : requestedEmployeeId;
        boolean onBehalf = !employeeId.equals(authorization.ownEmployeeId(actor));
        if (onBehalf) {
            grants.requireCoverage(actor, employeeId, start, end);
        }
        AvailabilityRecord candidate;
        try {
            candidate = new AvailabilityRecord(employeeId, type, start, end, reason, note, clock.instant());
        } catch (IllegalArgumentException exception) {
            throw new OrganizationService.OrganizationValidationException(exception.getMessage());
        }
        AvailabilityRecord saved = records.save(candidate);
        if (onBehalf) auditOnBehalf(actor, "AVAILABILITY_CREATED_ON_BEHALF", saved);
        return saved;
    }

    @Transactional
    public AvailabilityRecord update(long id, String tag, Long requestedEmployeeId, AvailabilityRecord.Type type,
            LocalDate start, LocalDate end, String reason, String note, Authentication actor) {
        AvailabilityRecord record = locked(id, actor);
        version(tag, record.getRowVersion());
        if (requestedEmployeeId != null && !requestedEmployeeId.equals(record.getEmployeeId())) {
            throw new OrganizationService.OrganizationNotFound("Availability not found.");
        }
        requireWriteCoverage(actor, record, start, end);
        try {
            record.update(type, start, end, reason, note, clock.instant());
        } catch (IllegalArgumentException exception) {
            throw new OrganizationService.OrganizationValidationException(exception.getMessage());
        }
        if (!record.getEmployeeId().equals(authorization.ownEmployeeId(actor))) {
            auditOnBehalf(actor, "AVAILABILITY_UPDATED_ON_BEHALF", record);
        }
        return record;
    }

    @Transactional
    public AvailabilityRecord approve(long id, String tag, String decisionReason, Authentication actor) {
        requireManagerOrAdmin(actor);
        AvailabilityRecord record = records.findByIdForUpdate(id)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Availability record not found."));
        version(tag, record.getRowVersion());
        record.approve(clock.instant());
        AvailabilityRecord saved = records.save(record);
        auditApproval(actor, "AVAILABILITY_APPROVED", saved, decisionReason);
        if (scheduling != null) scheduling.reconcile(actor);
        return saved;
    }

    @Transactional
    public AvailabilityRecord reject(long id, String tag, String decisionReason, Authentication actor) {
        requireManagerOrAdmin(actor);
        AvailabilityRecord record = records.findByIdForUpdate(id)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Availability record not found."));
        version(tag, record.getRowVersion());
        record.reject(clock.instant());
        AvailabilityRecord saved = records.save(record);
        auditApproval(actor, "AVAILABILITY_REJECTED", saved, decisionReason);
        return saved;
    }

    private void requireManagerOrAdmin(Authentication actor) {
        boolean managerOrAdmin = actor.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .anyMatch(a -> "ROLE_MANAGER".equals(a) || "ROLE_ADMIN".equals(a));
        if (!authorization.isOrganizationScoped(actor) || !managerOrAdmin
                || !authorization.hasPermission(actor, "AVAILABILITY.READ")) {
            throw new AccessDeniedException("Manager or Admin availability approval authority is required.");
        }
    }

    private void auditApproval(Authentication actor, String action, AvailabilityRecord record,
            String decisionReason) {
        UserAccount account = accounts.findByUsernameIgnoreCase(actor.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated account attribution is unavailable."));
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        audit.append(account.getId(), "USER", action, "AVAILABILITY_RECORD", record.getId(),
                now, null, null, "status=PENDING",
                "status=" + record.getStatus()
                        + (decisionReason == null || decisionReason.isBlank()
                        ? "" : ";reason=" + decisionReason.trim()),
                "AVAILABILITY", now);
    }

    @Transactional
    public void withdraw(long id, String tag, Authentication actor) {
        AvailabilityRecord record = locked(id, actor);
        version(tag, record.getRowVersion());
        requireWriteCoverage(actor, record, record.getStartDate(), record.getEndDate());
        try {
            record.withdraw(clock.instant());
        } catch (IllegalArgumentException exception) {
            throw new OrganizationService.OrganizationValidationException(exception.getMessage());
        }
        if (!record.getEmployeeId().equals(authorization.ownEmployeeId(actor))) {
            auditOnBehalf(actor, "AVAILABILITY_WITHDRAWN_ON_BEHALF", record);
        }
    }

    private AvailabilityRecord locked(long id, Authentication actor) {
        AvailabilityRecord record = records.findByIdForUpdate(id)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Availability not found."));
        Long own = authorization.ownEmployeeId(actor);
        if (record.getEmployeeId().equals(own)) {
            requireOwnPermission(actor);
            return record;
        }
        grants.requireCoverage(actor, record.getEmployeeId(), record.getStartDate(), record.getEndDate());
        return record;
    }

    private void requireWriteCoverage(Authentication actor, AvailabilityRecord record,
            LocalDate newStart, LocalDate newEnd) {
        if (record.getEmployeeId().equals(authorization.ownEmployeeId(actor))) {
            requireOwnPermission(actor);
            return;
        }
        grants.requireCoverage(actor, record.getEmployeeId(), newStart, newEnd);
    }

    private Long requireOwnEmployee(Authentication actor) {
        Long id = authorization.ownEmployeeId(actor);
        if (id == null) throw new AccessDeniedException("Availability management requires own employee scope.");
        requireOwnPermission(actor);
        return id;
    }

    private void requireOwnPermission(Authentication actor) {
        if (!authorization.hasPermission(actor, "AVAILABILITY.MANAGE_OWN")) {
            throw new AccessDeniedException("Availability management requires own-scope permission.");
        }
    }

    private void auditOnBehalf(Authentication actor, String action, AvailabilityRecord record) {
        UserAccount account = accounts.findByUsernameIgnoreCase(actor.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated account attribution is unavailable."));
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        audit.append(account.getId(), "USER", action, "AVAILABILITY_RECORD", record.getId(),
                now, null, null, null,
                "employeeId=" + record.getEmployeeId() + ";type=" + record.getAvailabilityType()
                        + ";startDate=" + record.getStartDate() + ";endDate=" + record.getEndDate(),
                "AVAILABILITY", now);
    }

    private static void version(String supplied, long actual) {
        if (supplied == null || !supplied.replace("\"", "").equals(Long.toString(actual))) {
            throw new OrganizationService.InvalidOrganizationState("If-Match version is stale.");
        }
    }
}
