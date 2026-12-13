package com.holidayroster.handover.application;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.handover.domain.HandoverItem;
import com.holidayroster.handover.domain.HandoverReport;
import com.holidayroster.handover.infrastructure.HandoverItemRepository;
import com.holidayroster.handover.infrastructure.HandoverReportRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.TeamMembership;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.TeamMembershipRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.roster.domain.Assignment;
import com.holidayroster.roster.domain.RosterSlot;
import com.holidayroster.roster.domain.RosterVersion;
import com.holidayroster.roster.infrastructure.AssignmentRepository;
import com.holidayroster.roster.infrastructure.RosterSlotRepository;
import com.holidayroster.roster.infrastructure.RosterVersionRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HandoverService {
    private final HandoverReportRepository reports;
    private final HandoverItemRepository items;
    private final AssignmentRepository assignments;
    private final RosterVersionRepository versions;
    private final RosterSlotRepository slots;
    private final UserAccountRepository accounts;
    private final EmployeeRepository employees;
    private final TeamMembershipRepository memberships;
    private final OrganizationAuthorization authorization;
    private final AuditEventRepository audit;
    private final Clock clock;

    public HandoverService(HandoverReportRepository reports, HandoverItemRepository items,
                           AssignmentRepository assignments, RosterVersionRepository versions,
                           RosterSlotRepository slots,
                           UserAccountRepository accounts, EmployeeRepository employees,
                           TeamMembershipRepository memberships, OrganizationAuthorization authorization,
                           AuditEventRepository audit, Clock clock) {
        this.reports = reports;
        this.items = items;
        this.assignments = assignments;
        this.versions = versions;
        this.slots = slots;
        this.accounts = accounts;
        this.employees = employees;
        this.memberships = memberships;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<HandoverView> list(Long assignmentId, int page, int pageSize, Authentication actor) {
        requireHandoverParticipantRole(actor);
        requireRead(actor);
        UserAccount account = account(actor);
        Page<HandoverReport> result;
        if (authorization.isOrganizationScoped(actor)) {
            result = assignmentId == null
                    ? reports.findAll(PageRequest.of(page, pageSize))
                    : reports.findByAssignmentIdOrderByCreatedAtUtcDesc(assignmentId, PageRequest.of(page, pageSize));
        } else {
            var teamIds = authorization.teamScopes(actor);
            if (teamIds.isEmpty()) {
                result = reports.findVisible(account.getId(), account.getEmployeeId(), assignmentId,
                        List.of(-1L), PageRequest.of(page, pageSize));
            } else {
                result = reports.findVisible(account.getId(), account.getEmployeeId(), assignmentId,
                        teamIds, PageRequest.of(page, pageSize));
            }
        }
        return result.map(this::view);
    }

    @Transactional(readOnly = true)
    public HandoverView get(long reportId, Authentication actor) {
        requireHandoverParticipantRole(actor);
        requireRead(actor);
        HandoverReport report = reports.findById(reportId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Handover report not found."));
        if (!canRead(report, actor)) {
            throw new OrganizationService.OrganizationNotFound("Handover report not found.");
        }
        return view(report);
    }

    @Transactional
    public HandoverView create(Long assignmentId, Long supersedesId, String summary,
                               List<ItemInput> itemInputs, Authentication actor) {
        requireHandoverParticipantRole(actor);
        if (!authorization.hasPermission(actor, "HANDOVER.CREATE")) {
            throw new AccessDeniedException("Handover creation permission is required.");
        }
        UserAccount account = account(actor);
        if (assignmentId == null) {
            var published = assignments.findAll().stream()
                    .filter(a -> Objects.equals(a.getEmployeeId(), account.getEmployeeId()))
                    .filter(a -> a.getStatus() == Assignment.Status.PUBLISHED)
                    .filter(a -> {
                        RosterVersion v = versions.findById(a.getRosterVersionId()).orElse(null);
                        return v != null && v.getStatus() == RosterVersion.Status.PUBLISHED;
                    }).toList();
            if (published.size() != 1) {
                throw new OrganizationService.OrganizationValidationException(
                        "A single published assignment could not be determined. Open the assignment first and retry.");
            }
            assignmentId = published.getFirst().getId();
        }
        Assignment assignment = assignments.findById(assignmentId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Assignment not found."));
        RosterVersion version = versions.findById(assignment.getRosterVersionId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Assignment not found."));
        if (assignment.getStatus() != Assignment.Status.PUBLISHED || version.getStatus() != RosterVersion.Status.PUBLISHED
                || !Objects.equals(account.getEmployeeId(), assignment.getEmployeeId())) {
            throw new OrganizationService.OrganizationNotFound("A published assignment belonging to the current employee is required.");
        }
        if (supersedesId != null) {
            HandoverReport prior = reports.findById(supersedesId)
                    .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Prior handover report not found."));
            if (!prior.getAssignmentId().equals(assignmentId) || prior.getStatus() != HandoverReport.Status.SUBMITTED) {
                throw new OrganizationService.OrganizationValidationException("An addendum must reference a submitted report for the same assignment.");
            }
        }
        if (itemInputs == null) itemInputs = List.of();
        if (itemInputs.size() > Short.MAX_VALUE) {
            throw new OrganizationService.OrganizationValidationException("Too many handover items.");
        }
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        HandoverReport report;
        try {
            report = reports.saveAndFlush(new HandoverReport(assignmentId, account.getId(), summary, supersedesId, now));
            List<HandoverItem> newItems = new ArrayList<>();
            for (int i = 0; i < itemInputs.size(); i++) {
                ItemInput input = itemInputs.get(i);
                newItems.add(new HandoverItem(report.getId(), i + 1, input.itemType(), input.title(), input.content(), now));
            }
            items.saveAll(newItems);
        } catch (IllegalArgumentException ex) {
            throw new OrganizationService.OrganizationValidationException(ex.getMessage());
        }
        audit.append(account.getId(), "USER", "HANDOVER_SUBMITTED", "HANDOVER_REPORT", report.getId(),
                now, null, null, null, "assignmentId=" + assignmentId, "handover", now);
        return view(report);
    }

    private HandoverView view(HandoverReport report) {
        UserAccount account = accounts.findById(report.getAuthorUserAccountId()).orElse(null);
        Employee author = account == null ? null : employees.findById(account.getEmployeeId()).orElse(null);
        List<ItemView> itemViews = items.findByHandoverReportIdOrderByItemOrderAsc(report.getId()).stream()
                .map(item -> new ItemView(item.getId(), item.getItemType().name(), item.getTitle(),
                        item.getContent(), item.getItemOrder(), item.getCreatedAtUtc()))
                .toList();
        return new HandoverView(report.getId(), report.getAssignmentId(), report.getSupersedesHandoverReportId(),
                report.getAuthorUserAccountId(), author == null ? null : author.getDisplayName(),
                report.getStatus().name(), report.getSummary(), report.getCreatedAtUtc(),
                report.getSubmittedAtUtc(), itemViews);
    }

    private boolean canRead(HandoverReport report, Authentication actor) {
        if (authorization.isOrganizationScoped(actor)) return true;
        UserAccount account = account(actor);
        if (report.getAuthorUserAccountId().equals(account.getId())) return true;
        Assignment assignment = assignments.findById(report.getAssignmentId()).orElse(null);
        if (assignment == null) return false;
        if (Objects.equals(assignment.getEmployeeId(), account.getEmployeeId())) return true;
        var teamIds = authorization.teamScopes(actor);
        if (teamIds.isEmpty()) return false;
        RosterSlot slot = slots.findById(assignment.getRosterSlotId()).orElse(null);
        if (slot == null) return false;
        LocalDate date = versions.findHolidayDateSnapshot(assignment.getRosterVersionId(), slot.getHolidayId())
                .orElse(null);
        if (date == null) return false;
        return memberships.findEffectiveOn(date).stream()
                .anyMatch(m -> m.getEmployeeId().equals(assignment.getEmployeeId()) && teamIds.contains(m.getTeamId()));
    }

    private void requireHandoverParticipantRole(Authentication actor) {
        boolean allowed = (authorization.hasRole(actor, "TEAM_LEAD") || authorization.hasRole(actor, "MEMBER"))
                && !authorization.hasRole(actor, "ADMIN")
                && !authorization.hasRole(actor, "MANAGER");
        if (!allowed) {
            throw new AccessDeniedException("Handover access is restricted to Team Leads and Members.");
        }
    }

    private void requireRead(Authentication actor) {
        if (!authorization.hasPermission(actor, "HANDOVER.READ")
                || (!authorization.isOrganizationScoped(actor) && authorization.ownEmployeeId(actor) == null
                && authorization.teamScopes(actor).isEmpty())) {
            throw new AccessDeniedException("Handover read permission and resource scope are required.");
        }
    }

    private UserAccount account(Authentication actor) {
        return accounts.findByUsernameIgnoreCase(actor.getName())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Authenticated account not found."));
    }

    public record ItemInput(HandoverItem.Type itemType, String title, String content) { }
    public record ItemView(Long id, String itemType, String title, String content, int itemOrder,
                           LocalDateTime createdAtUtc) { }
    public record HandoverView(Long id, Long assignmentId, Long supersedesHandoverReportId,
                               Long authoredByUserAccountId, String authoredByDisplayName,
                               String status, String summary, LocalDateTime createdAtUtc,
                               LocalDateTime submittedAtUtc, List<ItemView> items) { }
}
