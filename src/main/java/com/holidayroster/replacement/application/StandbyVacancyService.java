package com.holidayroster.replacement.application;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.replacement.domain.StandbyVacancy;
import com.holidayroster.replacement.infrastructure.StandbyVacancyRepository;
import com.holidayroster.roster.application.RosterService;
import com.holidayroster.roster.domain.RosterSlot;
import com.holidayroster.roster.domain.RosterVersion;
import com.holidayroster.roster.infrastructure.RosterSlotRepository;
import com.holidayroster.roster.infrastructure.RosterVersionRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StandbyVacancyService {
    private final StandbyVacancyRepository vacancies;
    private final RosterVersionRepository versions;
    private final RosterSlotRepository slots;
    private final RosterService rosters;
    private final UserAccountRepository accounts;
    private final OrganizationAuthorization authorization;
    private final AuditEventRepository audit;
    private final Clock clock;

    public StandbyVacancyService(StandbyVacancyRepository vacancies,
            RosterVersionRepository versions, RosterSlotRepository slots,
            RosterService rosters, UserAccountRepository accounts,
            OrganizationAuthorization authorization, AuditEventRepository audit, Clock clock) {
        this.vacancies = vacancies;
        this.versions = versions;
        this.slots = slots;
        this.rosters = rosters;
        this.accounts = accounts;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<StandbyVacancy> list(StandbyVacancy.Status status, Authentication actor) {
        requireOrganizationPermission(actor, "ROSTER.READ");
        return status == null ? vacancies.findAllByOrderByCreatedAtUtcAscIdAsc()
                : vacancies.findByStatusOrderByCreatedAtUtcAscIdAsc(status);
    }

    @Transactional
    public Resolution resolve(long vacancyId, Long employeeId, String reason,
            String ifMatch, Authentication actor) {
        requireOrganizationPermission(actor, "ROSTER.MANUAL_ASSIGN");
        StandbyVacancy vacancy = vacancies.findByIdForUpdate(vacancyId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Standby vacancy not found."));
        if (vacancy.getStatus() != StandbyVacancy.Status.OPEN) {
            throw new OrganizationService.InvalidOrganizationState("Standby vacancy has already been resolved.");
        }
        RosterVersion version = versions.findById(vacancy.getRosterVersionId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster revision not found."));
        if (version.getStatus() != RosterVersion.Status.DRAFT) {
            throw new OrganizationService.InvalidOrganizationState(
                    "Only the open draft revision can resolve this Standby vacancy.");
        }
        RosterSlot slot = slots.findById(vacancy.getRosterSlotId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Standby slot not found."));
        if (slot.getSlotType() != RosterSlot.Type.STANDBY
                || !slot.getRosterVersionId().equals(version.getId())
                || !slot.getHolidayId().equals(vacancy.getHolidayId())) {
            throw new OrganizationService.InvalidOrganizationState(
                    "The stored Standby vacancy no longer matches its roster slot.");
        }
        UserAccount actorAccount = accounts.findByUsernameIgnoreCase(actor.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated account attribution is unavailable."));
        rosters.addStandbyVacancyAssignment(vacancy.getId(), version.getId(), vacancy.getHolidayId(),
                slot.getSlotNumber(), employeeId, reason, ifMatch, actor);
        try {
            vacancy.resolve(actorAccount.getId(), employeeId, reason, clock.instant());
        } catch (IllegalArgumentException | IllegalStateException exception) {
            throw new OrganizationService.InvalidOrganizationState(exception.getMessage());
        }
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        audit.append(actorAccount.getId(), "USER", "STANDBY_VACANCY_RESOLVED",
                "STANDBY_VACANCY", vacancy.getId(), now, null, null,
                "status=OPEN;rosterVersionId=" + version.getId(),
                truncate("status=RESOLVED;selectedEmployeeId=" + employeeId
                        + ";reason=" + reason.trim() + ";rosterVersionId=" + version.getId()),
                "ROSTER", now);
        return new Resolution(vacancy, version.getRowVersion());
    }

    public record Resolution(StandbyVacancy vacancy, long rosterVersionRowVersion) { }

    private void requireOrganizationPermission(Authentication actor, String permission) {
        if (!authorization.hasPermission(actor, permission) || !authorization.isOrganizationScoped(actor)) {
            throw new AccessDeniedException("The required organization-scoped permission is not granted.");
        }
    }

    private static String truncate(String value) {
        return value.length() <= 255 ? value : value.substring(0, 255);
    }
}
