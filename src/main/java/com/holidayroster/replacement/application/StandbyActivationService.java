package com.holidayroster.replacement.application;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.domain.TeamMembership;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.TeamMembershipRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.replacement.domain.StandbyActivation;
import com.holidayroster.replacement.infrastructure.StandbyActivationRepository;
import com.holidayroster.roster.domain.Assignment;
import com.holidayroster.roster.domain.RosterSlot;
import com.holidayroster.roster.infrastructure.AssignmentRepository;
import com.holidayroster.roster.infrastructure.RosterSlotRepository;
import com.holidayroster.roster.infrastructure.RosterVersionRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StandbyActivationService {
    private final StandbyActivationRepository activations;
    private final AssignmentRepository assignments;
    private final RosterSlotRepository slots;
    private final RosterVersionRepository versions;
    private final TeamMembershipRepository memberships;
    private final UserAccountRepository accounts;
    private final OrganizationAuthorization authorization;
    private final AuditEventRepository audit;
    private final Clock clock;

    public StandbyActivationService(StandbyActivationRepository activations,
                                    AssignmentRepository assignments, RosterSlotRepository slots,
                                    RosterVersionRepository versions,
                                    TeamMembershipRepository memberships, UserAccountRepository accounts,
                                    OrganizationAuthorization authorization, AuditEventRepository audit,
                                    Clock clock) {
        this.activations = activations;
        this.assignments = assignments;
        this.slots = slots;
        this.versions = versions;
        this.memberships = memberships;
        this.accounts = accounts;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public ActivationView activate(ActivationInput input, Authentication actor) {
        if (!authorization.hasPermission(actor, "STANDBY.ACTIVATE")) {
            throw new AccessDeniedException("STANDBY.ACTIVATE permission is required.");
        }
        UserAccount account = accounts.findByUsernameIgnoreCase(actor.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated account attribution is unavailable."));
        Assignment standby = assignments.findByIdForUpdate(input.standbyAssignmentId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Standby assignment not found."));
        Assignment primary = assignments.findByIdForUpdate(input.primaryAssignmentId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Primary assignment not found."));
        RosterSlot standbySlot = slots.findById(standby.getRosterSlotId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Standby slot not found."));
        RosterSlot primarySlot = slots.findById(primary.getRosterSlotId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Primary slot not found."));
        if (standbySlot.getSlotType() != RosterSlot.Type.STANDBY
                || primarySlot.getSlotType() != RosterSlot.Type.PRIMARY
                || !standby.getHolidayId().equals(primary.getHolidayId())
                || !standby.getRosterVersionId().equals(primary.getRosterVersionId())) {
            throw new OrganizationService.OrganizationValidationException(
                    "Standby and Primary assignments must refer to the same published roster version and holiday.");
        }
        if (standby.getStatus() != Assignment.Status.PUBLISHED
                || (primary.getStatus() != Assignment.Status.PUBLISHED && primary.getStatus() != Assignment.Status.CURRENT)) {
            throw new OrganizationService.OrganizationValidationException("Only published assignment history can be activated.");
        }
        LocalDate holidayDate = versions.findHolidayDateSnapshot(
                        primary.getRosterVersionId(), primary.getHolidayId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Assignment holiday date not found."));
        requireResourceScope(actor, standby.getEmployeeId(), holidayDate);
        activations.findByPrimaryAssignmentIdForUpdate(primary.getId()).ifPresent(existing -> {
            throw new OrganizationService.InvalidOrganizationState("Standby activation already exists for this Primary assignment.");
        });
        if (input.reason() == null || input.reason().isBlank() || input.reason().trim().length() > 1000) {
            throw new OrganizationService.OrganizationValidationException("A reason of at most 1000 characters is required.");
        }
        String reason = input.reason().trim();
        Instant now = clock.instant();
        StandbyActivation activation = activations.saveAndFlush(new StandbyActivation(
                standby.getId(), primary.getId(), standby.getEmployeeId(),
                account.getId(), reason, now));
        LocalDateTime at = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        audit.append(account.getId(), "USER", "STANDBY_ACTIVATED", "STANDBY_ACTIVATION",
                activation.getId(), at, reason, null,
                "primaryAssignmentId=" + primary.getId() + ";standbyAssignmentId=" + standby.getId(),
                "activatedForEmployeeId=" + standby.getEmployeeId(), "STANDBY", at);
        return new ActivationView(activation.getId(), activation.getStandbyAssignmentId(),
                activation.getPrimaryAssignmentId(), activation.getActivatedForEmployeeId(),
                activation.getActivatedByUserAccountId(), activation.getActivatedAtUtc(), activation.getStatus());
    }

    private void requireResourceScope(Authentication actor, Long employeeId, LocalDate date) {
        if (authorization.isOrganizationScoped(actor) || Objects.equals(authorization.ownEmployeeId(actor), employeeId)) return;
        var scopes = authorization.teamScopes(actor);
        if (scopes.isEmpty() || memberships.findEffectiveOn(date).stream()
                .noneMatch(m -> m.getEmployeeId().equals(employeeId) && scopes.contains(m.getTeamId()))) {
            throw new AccessDeniedException("Standby activation is outside the caller's authorized scope.");
        }
    }

    public record ActivationInput(Long standbyAssignmentId, Long primaryAssignmentId, String reason) { }
    public record ActivationView(Long id, Long standbyAssignmentId, Long primaryAssignmentId,
                                 Long activatedForEmployeeId, Long activatedByUserAccountId,
                                 Instant activatedAtUtc, String status) { }
}
