package com.holidayroster.authorization.application;

import com.holidayroster.account.application.SessionRevoker;
import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.authorization.domain.ApprovalAuthorityGrant;
import com.holidayroster.authorization.infrastructure.ApprovalAuthorityGrantRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.application.OrganizationBusinessDatePolicy;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.TeamRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApprovalGrantService {
    private static final String AUTHORITY = "REPLACEMENT.APPROVE";
    private final ApprovalAuthorityGrantRepository grants;
    private final UserAccountRepository accounts;
    private final TeamRepository teams;
    private final OrganizationAuthorization authorization;
    private final AuditEventRepository audit;
    private final Clock clock;
    private final SessionRevoker sessionRevoker;
    private final OrganizationBusinessDatePolicy businessDates;

    public ApprovalGrantService(ApprovalAuthorityGrantRepository grants, UserAccountRepository accounts,
                                TeamRepository teams, OrganizationAuthorization authorization,
                                AuditEventRepository audit, Clock clock) {
        this(grants, accounts, teams, authorization, audit, clock, null,
                OrganizationBusinessDatePolicy.fixedForTest(clock, ZoneOffset.UTC));
    }

    @Autowired
    public ApprovalGrantService(ApprovalAuthorityGrantRepository grants, UserAccountRepository accounts,
                                TeamRepository teams, OrganizationAuthorization authorization,
                                AuditEventRepository audit, Clock clock, SessionRevoker sessionRevoker,
                                OrganizationBusinessDatePolicy businessDates) {
        this.grants = grants;
        this.accounts = accounts;
        this.teams = teams;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
        this.sessionRevoker = sessionRevoker;
        this.businessDates = businessDates;
    }

    @Transactional(readOnly = true)
    public Page<GrantView> list(int page, int pageSize, Authentication actor) {
        UserAccount caller = accountFor(actor);
        Page<ApprovalAuthorityGrant> result;
        if (authorization.hasOrganizationPermission(actor, "ORG.AUTHORITY.MANAGE", false)) {
            result = grants.findAllByOrderByIdDesc(PageRequest.of(page, pageSize));
        } else {
            List<ApprovalAuthorityGrant> callerGrants = activeGrants(caller.getId(), businessDates.today());
            if (callerGrants.stream().anyMatch(g -> g.getScopeType().equals("ORGANISATION"))) {
                result = grants.findAllByOrderByIdDesc(PageRequest.of(page, pageSize));
            } else {
                Set<Long> teamIds = callerGrants.stream().map(ApprovalAuthorityGrant::getTeamId)
                        .filter(id -> id != null).collect(java.util.stream.Collectors.toUnmodifiableSet());
                if (teamIds.isEmpty()) throw new AccessDeniedException("Scoped approval-grant visibility is not authorized.");
                result = grants.findByScopeTypeAndTeamIdInOrderByIdDesc(
                        "TEAM", List.copyOf(teamIds), PageRequest.of(page, pageSize));
            }
        }
        return result.map(this::view);
    }

    @Transactional
    public GrantView create(CreateGrant input, Authentication actor) {
        requireAuthorityManagement(actor);
        UserAccount grantor = accountFor(actor);
        if (grantor.getId().equals(input.userAccountId())) {
            throw new AccessDeniedException("Grantors cannot grant approval authority to themselves.");
        }
        UserAccount recipient = accounts.findById(input.userAccountId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("User account not found."));
        if (!recipient.isActive()) {
            throw new OrganizationService.OrganizationValidationException("Approval authority can only be granted to an active account.");
        }
        if (input.scopeType() == null || input.validFrom() == null || input.validUntil() == null
                || input.validUntil().isBefore(input.validFrom())) {
            throw new OrganizationService.OrganizationValidationException("A valid scope and inclusive validity interval are required.");
        }
        if (input.scopeType() == ApprovalAuthorityGrant.ScopeType.TEAM) {
            if (input.scopeId() == null || !teams.existsById(input.scopeId())) {
                throw new OrganizationService.OrganizationValidationException("An existing team is required for TEAM scope.");
            }
        } else if (input.scopeId() != null) {
            throw new OrganizationService.OrganizationValidationException("ORGANISATION scope must not include a scopeId.");
        }
        String reason = requiredText(input.reason(), 1000, "reason");
        Instant now = clock.instant();
        ApprovalAuthorityGrant grant = grants.save(new ApprovalAuthorityGrant(
                recipient.getId(), input.scopeType(), input.scopeId(), input.validFrom(), input.validUntil(),
                grantor.getId(), reason, now));
        if (sessionRevoker != null) sessionRevoker.revoke(recipient.getUsername());
        audit(grantor.getId(), "APPROVAL_GRANT_CREATED", grant.getId(), null,
                "accountId=" + recipient.getId() + ";scope=" + grant.getScopeType()
                        + ";scopeId=" + grant.getTeamId() + ";validFrom=" + grant.getValidFrom()
                        + ";validUntil=" + grant.getValidTo(), reason, now);
        return view(grant);
    }

    @Transactional
    public void revoke(long grantId, String ifMatch, Authentication actor) {
        requireAuthorityManagement(actor);
        ApprovalAuthorityGrant grant = grants.findByIdForUpdate(grantId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Approval grant not found."));
        requireVersion(ifMatch, grant.getRowVersion());
        if (grant.getRevokedAtUtc() != null) {
            throw new OrganizationService.InvalidOrganizationState("Approval grant has already been revoked.");
        }
        UserAccount revoker = accountFor(actor);
        Instant now = clock.instant();
        grant.revoke(revoker.getId(), now);
        accounts.findById(grant.getUserAccountId()).ifPresent(account -> {
            if (sessionRevoker != null) sessionRevoker.revoke(account.getUsername());
        });
        audit(revoker.getId(), "APPROVAL_GRANT_REVOKED", grant.getId(),
                "accountId=" + grant.getUserAccountId() + ";scope=" + grant.getScopeType()
                        + ";scopeId=" + grant.getTeamId(), "revokedAtUtc=" + now,
                "Approval authority revoked.", now);
    }

    private List<ApprovalAuthorityGrant> activeGrants(Long accountId, LocalDate today) {
        return grants.findByUserAccountIdAndAuthorityCodeAndRevokedAtUtcIsNullAndValidFromLessThanEqualAndValidToGreaterThanEqual(
                accountId, AUTHORITY, today, today);
    }

    private GrantView view(ApprovalAuthorityGrant grant) {
        String status = grant.getRevokedAtUtc() != null ? "REVOKED"
                : businessDates.today().isAfter(grant.getValidTo()) ? "EXPIRED" : "ACTIVE";
        return new GrantView(grant.getId(), grant.getUserAccountId(), grant.getAuthorityCode(),
                grant.getScopeType(), grant.getTeamId(), grant.getValidFrom(), grant.getValidTo(),
                grant.getGrantedByUserAccountId(), grant.getReason(), status, grant.getRowVersion());
    }

    private void requireAuthorityManagement(Authentication actor) {
        if (!authorization.hasOrganizationPermission(actor, "ORG.AUTHORITY.MANAGE", false)) {
            throw new AccessDeniedException("Organization authority-management permission and scope are required.");
        }
    }

    private UserAccount accountFor(Authentication actor) {
        if (actor == null || !actor.isAuthenticated()) throw new AccessDeniedException("Authentication is required.");
        return accounts.findByUsernameIgnoreCase(actor.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated account attribution is unavailable."));
    }

    private void audit(Long actorId, String action, Long grantId, String before, String after,
                       String reason, Instant now) {
        LocalDateTime timestamp = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        audit.append(actorId, "USER", action, "APPROVAL_AUTHORITY_GRANT", grantId, timestamp,
                reason, null, before, after, "AUTHORIZATION", timestamp);
    }

    private static String requiredText(String value, int maxLength, String field) {
        if (value == null || value.isBlank() || value.trim().length() > maxLength) {
            throw new OrganizationService.OrganizationValidationException(
                    field + " is required and must be at most " + maxLength + " characters.");
        }
        return value.trim();
    }

    private static void requireVersion(String supplied, long actual) {
        if (supplied == null || !supplied.replace("\"", "").equals(Long.toString(actual))) {
            throw new OrganizationService.InvalidOrganizationState("If-Match version is stale.");
        }
    }

    public record CreateGrant(Long userAccountId, ApprovalAuthorityGrant.ScopeType scopeType, Long scopeId,
                              LocalDate validFrom, LocalDate validUntil, String reason) { }
    public record GrantView(Long id, Long userAccountId, String permission, String scopeType, Long scopeId,
                            LocalDate validFrom, LocalDate validUntil, Long grantedByUserAccountId,
                            String reason, String status, long rowVersion) { }
}
