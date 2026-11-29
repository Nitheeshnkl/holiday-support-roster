package com.holidayroster.availability.application;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.availability.domain.AvailabilityOnBehalfGrant;
import com.holidayroster.availability.infrastructure.AvailabilityOnBehalfGrantRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.application.OrganizationBusinessDatePolicy;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.account.infrastructure.AccountAuthorityRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AvailabilityGrantService {
    private final AvailabilityOnBehalfGrantRepository grants;
    private final UserAccountRepository accounts;
    private final EmployeeRepository employees;
    private final AccountAuthorityRepository authorities;
    private final OrganizationAuthorization authorization;
    private final AuditEventRepository audit;
    private final Clock clock;
    private final OrganizationBusinessDatePolicy businessDates;

    public AvailabilityGrantService(AvailabilityOnBehalfGrantRepository grants,
            UserAccountRepository accounts, EmployeeRepository employees,
            AccountAuthorityRepository authorities, OrganizationAuthorization authorization,
            AuditEventRepository audit, Clock clock, OrganizationBusinessDatePolicy businessDates) {
        this.grants = grants;
        this.accounts = accounts;
        this.employees = employees;
        this.authorities = authorities;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
        this.businessDates = businessDates;
    }

    @Transactional(readOnly = true)
    public List<AvailabilityOnBehalfGrant> list(Authentication actor) {
        requireAdmin(actor);
        return grants.findAllByOrderByIdDesc();
    }

    @Transactional
    public AvailabilityOnBehalfGrant create(Long granteeAccountId, Long employeeId,
            LocalDate from, LocalDate to, Authentication actor) {
        UserAccount grantor = requireAdmin(actor);
        UserAccount grantee = accounts.findById(granteeAccountId)
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Active grantee account not found."));
        if (!authorities.effectivePermissionCodes(granteeAccountId, businessDates.today())
                .contains("AVAILABILITY.MANAGE_ON_BEHALF")) {
            throw new OrganizationService.OrganizationValidationException(
                    "The grantee must have the approved AVAILABILITY.MANAGE_ON_BEHALF permission.");
        }
        Employee employee = employees.findByIdForUpdate(employeeId)
                .filter(e -> e.getStatus() == Employee.Status.ACTIVE)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Active employee not found."));
        if (grantee.getEmployeeId().equals(employee.getId())) {
            throw new OrganizationService.OrganizationValidationException(
                    "An employee cannot receive an on-behalf grant for their own availability.");
        }
        if (from == null || to == null || from.isBefore(businessDates.today()) || to.isBefore(from)) {
            throw new OrganizationService.OrganizationValidationException("A valid inclusive grant date interval is required.");
        }
        if (grants.countOverlapping(granteeAccountId, employeeId, from, to) > 0) {
            throw new OrganizationService.InvalidOrganizationState(
                    "An active grant already overlaps this employee and grantee interval.");
        }
        AvailabilityOnBehalfGrant grant = grants.save(new AvailabilityOnBehalfGrant(
                granteeAccountId, employeeId, from, to, grantor.getId(), clock.instant()));
        audit(grantor, "AVAILABILITY_ON_BEHALF_GRANTED", grant, "validFrom=" + from + ";validTo=" + to);
        return grant;
    }

    @Transactional
    public AvailabilityOnBehalfGrant revoke(Long grantId, String ifMatch, String reason,
            Authentication actor) {
        UserAccount grantor = requireAdmin(actor);
        AvailabilityOnBehalfGrant grant = grants.findByIdForUpdate(grantId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Availability grant not found."));
        if (!OrganizationService.etag(grant.getRowVersion()).equals(ifMatch)) {
            throw new OrganizationService.InvalidOrganizationState("If-Match version is stale.");
        }
        if (reason == null || reason.isBlank() || reason.trim().length() > 500) {
            throw new OrganizationService.OrganizationValidationException(
                    "A revocation reason of at most 500 characters is required.");
        }
        try {
            grant.revoke(clock.instant());
        } catch (IllegalArgumentException exception) {
            throw new OrganizationService.InvalidOrganizationState(exception.getMessage());
        }
        audit(grantor, "AVAILABILITY_ON_BEHALF_REVOKED", grant, "reason=" + reason.trim());
        return grant;
    }

    @Transactional(readOnly = true)
    public void requireCoverage(Authentication actor, Long employeeId, LocalDate from, LocalDate to) {
        if (!authorization.hasPermission(actor, "AVAILABILITY.MANAGE_ON_BEHALF")) {
            throw new AccessDeniedException("Availability on-behalf permission is required.");
        }
        employees.findById(employeeId)
                .filter(employee -> employee.getStatus() == Employee.Status.ACTIVE)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Active employee not found."));
        UserAccount account = accounts.findByUsernameIgnoreCase(actor.getName())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new AccessDeniedException("Authenticated account is unavailable."));
        if (grants.countCoverage(account.getId(), employeeId, from, to) == 0) {
            throw new AccessDeniedException("An active, date-scoped grant is required for this employee.");
        }
    }

    private UserAccount requireAdmin(Authentication actor) {
        if (!authorization.hasOrganizationPermission(actor, "ORG.USER.MANAGE", true)) {
            throw new AccessDeniedException("Organization administrator permission is required.");
        }
        return accounts.findByUsernameIgnoreCase(actor.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated account attribution is unavailable."));
    }

    private void audit(UserAccount actor, String action, AvailabilityOnBehalfGrant grant, String detail) {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        audit.append(actor.getId(), "USER", action, "AVAILABILITY_ON_BEHALF_GRANT",
                grant.getId(), now, null, null, null,
                shorten("granteeAccountId=" + grant.getGranteeUserAccountId() + ";employeeId="
                        + grant.getEmployeeId() + ";" + detail),
                "ORGANIZATION", now);
    }

    private static String shorten(String value) {
        return value.length() <= 255 ? value : value.substring(0, 255);
    }
}
