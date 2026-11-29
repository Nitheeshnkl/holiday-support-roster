package com.holidayroster.availability.web;

import com.holidayroster.availability.application.AvailabilityGrantService;
import com.holidayroster.availability.domain.AvailabilityOnBehalfGrant;
import com.holidayroster.organization.application.OrganizationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v2/availability/on-behalf-grants")
public class AvailabilityGrantController {
    private final AvailabilityGrantService service;

    public AvailabilityGrantController(AvailabilityGrantService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("@organizationAuthorization.hasOrganizationPermission(authentication, 'ORG.USER.MANAGE', true)")
    public List<GrantView> list(Authentication authentication) {
        return service.list(authentication).stream().map(GrantView::from).toList();
    }

    @PostMapping
    @PreAuthorize("@organizationAuthorization.hasOrganizationPermission(authentication, 'ORG.USER.MANAGE', true)")
    public ResponseEntity<GrantView> create(@Valid @RequestBody GrantInput input,
            Authentication authentication) {
        AvailabilityOnBehalfGrant grant = service.create(input.granteeUserAccountId(), input.employeeId(),
                input.validFrom(), input.validTo(), authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .eTag(OrganizationService.etag(grant.getRowVersion()))
                .body(GrantView.from(grant));
    }

    @PostMapping("/{grantId}/revoke")
    @PreAuthorize("@organizationAuthorization.hasOrganizationPermission(authentication, 'ORG.USER.MANAGE', true)")
    public ResponseEntity<GrantView> revoke(@PathVariable Long grantId,
            @RequestHeader("If-Match") String ifMatch, @Valid @RequestBody RevokeInput input,
            Authentication authentication) {
        AvailabilityOnBehalfGrant grant = service.revoke(grantId, ifMatch, input.reason(), authentication);
        return ResponseEntity.ok().eTag(OrganizationService.etag(grant.getRowVersion()))
                .body(GrantView.from(grant));
    }

    public record GrantInput(@NotNull Long granteeUserAccountId, @NotNull Long employeeId,
            @NotNull LocalDate validFrom, @NotNull LocalDate validTo) { }
    public record RevokeInput(@NotNull @Size(min = 1, max = 500) String reason) { }
    public record GrantView(Long id, Long granteeUserAccountId, Long employeeId,
            LocalDate validFrom, LocalDate validTo, Long grantedByUserAccountId,
            Instant createdAtUtc, Instant revokedAtUtc, long rowVersion) {
        static GrantView from(AvailabilityOnBehalfGrant grant) {
            return new GrantView(grant.getId(), grant.getGranteeUserAccountId(), grant.getEmployeeId(),
                    grant.getValidFrom(), grant.getValidTo(), grant.getGrantedByUserAccountId(),
                    grant.getCreatedAtUtc(), grant.getRevokedAtUtc(), grant.getRowVersion());
        }
    }
}
