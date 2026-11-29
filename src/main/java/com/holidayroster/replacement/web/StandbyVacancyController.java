package com.holidayroster.replacement.web;

import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.replacement.application.StandbyVacancyService;
import com.holidayroster.replacement.domain.StandbyVacancy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v2/standby-vacancies")
public class StandbyVacancyController {
    private final StandbyVacancyService service;

    public StandbyVacancyController(StandbyVacancyService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("@organizationAuthorization.hasOrganizationPermission(authentication, 'ROSTER.READ', false)")
    public List<VacancyView> list(
            @RequestParam(required = false) StandbyVacancy.Status status, Authentication actor) {
        return service.list(status, actor).stream().map(VacancyView::from).toList();
    }

    @PostMapping("/{vacancyId}/resolve")
    @PreAuthorize("@organizationAuthorization.hasOrganizationPermission(authentication, 'ROSTER.MANUAL_ASSIGN', false)")
    public ResponseEntity<VacancyView> resolve(@PathVariable Long vacancyId,
            @RequestHeader("If-Match") String ifMatch, @Valid @RequestBody ResolveInput input,
            Authentication actor) {
        StandbyVacancyService.Resolution resolution = service.resolve(
                vacancyId, input.employeeId(), input.reason(),
                ifMatch, actor);
        return ResponseEntity.ok().eTag(OrganizationService.etag(
                resolution.rosterVersionRowVersion())).body(VacancyView.from(resolution.vacancy()));
    }

    public record ResolveInput(@NotNull Long employeeId,
            @NotBlank @Size(max = 1000) String reason) { }

    public record VacancyView(Long id, Long replacementRequestId, Long sourceStandbyAssignmentId,
            Long rosterVersionId, Long rosterSlotId, Long holidayId, Long promotedEmployeeId,
            String status, Long resolvedByUserAccountId, Long selectedEmployeeId,
            String resolutionReason, Instant resolvedAtUtc, long rowVersion) {
        static VacancyView from(StandbyVacancy vacancy) {
            return new VacancyView(vacancy.getId(), vacancy.getReplacementRequestId(),
                    vacancy.getSourceStandbyAssignmentId(), vacancy.getRosterVersionId(),
                    vacancy.getRosterSlotId(), vacancy.getHolidayId(), vacancy.getPromotedEmployeeId(),
                    vacancy.getStatus().name(), vacancy.getResolvedByUserAccountId(),
                    vacancy.getSelectedEmployeeId(), vacancy.getResolutionReason(),
                    vacancy.getResolvedAtUtc(), vacancy.getRowVersion());
        }
    }
}
