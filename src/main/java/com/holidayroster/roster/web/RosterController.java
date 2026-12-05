package com.holidayroster.roster.web;

import com.holidayroster.roster.application.RosterService;
import com.holidayroster.roster.domain.GenerationRun;
import com.holidayroster.roster.domain.RosterPeriod;
import com.holidayroster.roster.domain.RosterSlot;
import com.holidayroster.roster.domain.RosterVersion;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
public class RosterController {
    private final RosterService service;

    public RosterController(RosterService service) {
        this.service = service;
    }

    @GetMapping({"/api/v1/roster-periods", "/api/v2/roster-periods"})
    public RosterPeriodList listPeriods(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
            Authentication authentication) {
        Page<RosterPeriod> result = service.listPeriods(page, pageSize, authentication);
        return new RosterPeriodList(result.getContent().stream().map(PeriodView::from).toList(), PageMeta.from(result));
    }

    @PostMapping({"/api/v1/roster-periods", "/api/v2/roster-periods"})
    @ResponseStatus(HttpStatus.CREATED)
    public PeriodView createPeriod(@Valid @RequestBody RosterPeriodInput input, Authentication authentication) {
        boolean requireHolidays = input.holidayIds() != null || input.recurringHolidayDates() != null;
        return PeriodView.from(service.createPeriod(input.periodCode(), input.periodName(),
                input.startDate(), input.endDate(), input.holidayIds(), input.recurringHolidayDates(),
                requireHolidays, authentication));
    }

    @GetMapping({"/api/v1/roster-periods/{periodId}", "/api/v2/roster-periods/{periodId}"})
    public PeriodDetailView getPeriod(@PathVariable long periodId, Authentication authentication) {
        RosterService.PeriodDetail detail = service.getPeriodDetail(periodId, authentication);
        return new PeriodDetailView(PeriodView.from(detail.period()),
                detail.holidays().stream().map(PeriodHolidayView::from).toList());
    }

    @PutMapping({"/api/v1/roster-periods/{periodId}/holidays", "/api/v2/roster-periods/{periodId}/holidays"})
    public List<PeriodHolidayView> updatePeriodHolidays(
            @PathVariable long periodId,
            @Valid @RequestBody PeriodHolidaysInput input,
            Authentication authentication) {
        return service.updatePeriodHolidays(periodId, input.holidayIds(), authentication).stream()
                .map(PeriodHolidayView::from).toList();
    }

    @PostMapping({"/api/v1/roster-periods/{periodId}/reconcile", "/api/v2/roster-periods/{periodId}/reconcile"})
    public RosterService.ReconciliationResult reconcile(
            @PathVariable long periodId,
            Authentication authentication) {
        return service.reconcileExistingHolidays(periodId, authentication);
    }

    @PostMapping({"/api/v1/roster-periods/{periodId}/generate", "/api/v2/roster-periods/{periodId}/generate"})
    public ResponseEntity<GenerationResultView> generate(
            @PathVariable long periodId,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(min = 8, max = 128) String idempotencyKey,
            @Valid @RequestBody(required = false) GenerationRequest request,
            Authentication authentication) {
        RosterService.GenerationResult result = service.generate(periodId, idempotencyKey,
                request == null ? null : request.algorithmVersion(),
                request == null ? null : request.policyVersion(), authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(GenerationResultView.from(result));
    }

    @GetMapping({"/api/v1/roster-periods/{periodId}/roster", "/api/v2/roster-periods/{periodId}/roster"})
    public RosterService.RosterView getRoster(
            @PathVariable long periodId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long versionId,
            Authentication authentication) {
        return service.getRoster(periodId, status, versionId, authentication);
    }

    @GetMapping({"/api/v1/roster-periods/{periodId}/generation-runs", "/api/v2/roster-periods/{periodId}/generation-runs"})
    public GenerationRunList listGenerationRuns(
            @PathVariable long periodId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
            Authentication authentication) {
        Page<GenerationRun> result = service.listGenerationRuns(periodId, page, pageSize, authentication);
        return new GenerationRunList(result.getContent().stream().map(GenerationRunView::from).toList(), PageMeta.from(result));
    }

    @GetMapping({"/api/v1/roster-versions/{versionId}/assignment-candidates", "/api/v2/roster-versions/{versionId}/assignment-candidates"})
    public CandidateList listDraftCandidates(
            @PathVariable long versionId,
            @RequestParam long holidayId,
            @RequestParam RosterSlot.Type slotType,
            @RequestParam @Min(1) int slotNumber,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
            Authentication authentication) {
        Page<RosterService.EmployeeCandidate> result = service.listDraftCandidates(versionId, holidayId,
                slotType, slotNumber, page, pageSize, authentication);
        return new CandidateList(result.getContent(), PageMeta.from(result));
    }

    @PostMapping({"/api/v1/roster-versions/{versionId}/assignments", "/api/v2/roster-versions/{versionId}/assignments"})
    public ResponseEntity<RosterService.AssignmentView> createDraftAssignment(
            @PathVariable long versionId,
            @RequestHeader("If-Match") String ifMatch,
            @Valid @RequestBody DraftAssignmentInput input,
            Authentication authentication) {
        var assignment = service.addDraftAssignment(versionId, input.holidayId(), input.slotType(),
                input.slotNumber(), input.employeeId(), input.reason(), ifMatch, authentication);
        long rowVersion = service.versionRowVersion(versionId);
        return ResponseEntity.status(HttpStatus.CREATED).eTag("\"" + rowVersion + "\"")
                .body(service.assignmentView(assignment));
    }

    @PatchMapping({"/api/v1/roster-versions/{versionId}/assignments/{assignmentId}", "/api/v2/roster-versions/{versionId}/assignments/{assignmentId}"})
    public ResponseEntity<RosterService.AssignmentView> updateDraftAssignment(
            @PathVariable long versionId,
            @PathVariable long assignmentId,
            @RequestHeader("If-Match") String ifMatch,
            @Valid @RequestBody AssignmentChangeInput input,
            Authentication authentication) {
        var assignment = service.updateDraftAssignment(versionId, assignmentId, input.employeeId(),
                input.reason(), ifMatch, authentication);
        long rowVersion = service.versionRowVersion(versionId);
        return ResponseEntity.ok().eTag("\"" + rowVersion + "\"").body(service.assignmentView(assignment));
    }

    @PostMapping({"/api/v1/roster-versions/{versionId}/revisions",
            "/api/v2/roster-versions/{versionId}/revisions"})
    public ResponseEntity<VersionView> createRevision(
            @PathVariable long versionId,
            @RequestHeader("If-Match") String ifMatch,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(min = 8, max = 128) String idempotencyKey,
            @Valid @RequestBody RosterRevisionInput input,
            Authentication authentication) {
        List<RosterService.RevisionChange> changes = input.changes().stream()
                .map(change -> new RosterService.RevisionChange(change.holidayId(), change.changeType(),
                        change.holidayDate(), change.primaryCount(), change.standbyCount(),
                        change.employeeId(), change.slotType(), change.slotNumber(),
                        change.cancelled()))
                .toList();
        RosterVersion version = service.createRevision(versionId, ifMatch, idempotencyKey,
                input.reason(), changes, authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .eTag("\"" + version.getRowVersion() + "\"")
                .body(VersionView.from(version));
    }

    @PostMapping({"/api/v1/roster-versions/{versionId}/publish", "/api/v2/roster-versions/{versionId}/publish"})
    public ResponseEntity<VersionView> publish(
            @PathVariable long versionId,
            @RequestHeader("If-Match") String ifMatch,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(min = 8, max = 128) String idempotencyKey,
            Authentication authentication) {
        RosterVersion version = service.publish(versionId, ifMatch, idempotencyKey, authentication);
        return ResponseEntity.ok().eTag("\"" + version.getRowVersion() + "\"").body(VersionView.from(version));
    }

    @PostMapping({"/api/v1/assignments/{assignmentId}/replace", "/api/v2/assignments/{assignmentId}/replace"})
    public ResponseEntity<VersionView> directReplace(
            @PathVariable long assignmentId,
            @Valid @RequestBody DirectReplacementInput input,
            Authentication authentication) {
        RosterVersion version = service.directReplaceAssignment(
                assignmentId, input.replacementEmployeeId(), input.reason(), authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .eTag("\"" + version.getRowVersion() + "\"")
                .body(VersionView.from(version));
    }

    @GetMapping({"/api/v1/assignments/{assignmentId}/explanation", "/api/v2/assignments/{assignmentId}/explanation"})
    public RosterService.AssignmentExplanationView getAssignmentExplanation(
            @PathVariable long assignmentId,
            Authentication authentication) {
        return service.getAssignmentExplanation(assignmentId, authentication);
    }

    public record RosterRevisionInput(@NotBlank @Size(min = 1, max = 1000) String reason,
                                      @NotNull List<RevisionChangeInput> changes) { }
    public record RevisionChangeInput(@NotNull Long holidayId,
                                      @NotNull RosterService.RevisionChangeType changeType,
                                      LocalDate holidayDate, Integer primaryCount,
                                      Integer standbyCount, Long employeeId,
                                      RosterSlot.Type slotType, Integer slotNumber,
                                      Boolean cancelled) { }
    public record RosterPeriodInput(@NotBlank @Size(max = 40) String periodCode,
                                    @NotBlank @Size(max = 120) String periodName,
                                    @NotNull LocalDate startDate, @NotNull LocalDate endDate,
                                    List<Long> holidayIds,
                                    List<LocalDate> recurringHolidayDates) {
        public RosterPeriodInput(String periodCode, String periodName, LocalDate startDate,
                                 LocalDate endDate, List<Long> holidayIds) {
            this(periodCode, periodName, startDate, endDate, holidayIds, null);
        }
    }
    public record PeriodHolidaysInput(@NotNull List<Long> holidayIds) { }
    public record PeriodHolidayView(Long id, String name, LocalDate holidayDate, int primaryCount,
                                    int standbyCount, String status, String category) {
        static PeriodHolidayView from(com.holidayroster.calendar.domain.Holiday h) {
            return new PeriodHolidayView(h.getId(), h.getName(), h.getHolidayDate(),
                    h.getPrimaryCount(), h.getStandbyCount(), h.getStatus().name(), h.getCategory());
        }
    }
    public record PeriodDetailView(PeriodView period, List<PeriodHolidayView> holidays) { }
    public record GenerationRequest(@Size(max = 40) String algorithmVersion,
                                    @Size(max = 40) String policyVersion) { }
    public record DraftAssignmentInput(@NotNull Long holidayId, @NotNull RosterSlot.Type slotType,
                                       @Min(1) int slotNumber, @NotNull Long employeeId,
                                       @NotBlank @Size(max = 1000) String reason) { }
    public record AssignmentChangeInput(@NotNull Long employeeId, @NotBlank @Size(max = 1000) String reason) { }
    public record DirectReplacementInput(@NotNull Long replacementEmployeeId,
                                         @NotBlank @Size(max = 1000) String reason) { }
    public record CandidateList(List<RosterService.EmployeeCandidate> items, PageMeta page) { }
    public record RosterPeriodList(List<PeriodView> items, PageMeta page) { }
    public record PeriodView(Long id, String periodCode, String periodName, LocalDate startDate,
                             LocalDate endDate, String status, long rowVersion) {
        static PeriodView from(RosterPeriod period) {
            return new PeriodView(period.getId(), period.getPeriodCode(), period.getPeriodName(),
                    period.getStartDate(), period.getEndDate(), period.getStatus().name(), period.getRowVersion());
        }
    }
    public record VersionView(Long id, int versionNumber, String status, long rowVersion, Long parentVersionId,
                              String rosterCode) {
        static VersionView from(RosterVersion version) {
            return new VersionView(version.getId(), version.getVersionNumber(), version.getStatus().name(),
                    version.getRowVersion(), version.getParentVersionId(), version.getRosterCode());
        }
    }
    public record GenerationResultView(Long generationRunId, VersionView rosterVersion, String feasibilitySummary,
                                       List<RosterService.StaffingGap> unresolvedGaps, List<String> explanations) {
        static GenerationResultView from(RosterService.GenerationResult result) {
            return new GenerationResultView(result.generationRunId(), VersionView.from(result.rosterVersion()),
                    result.feasibilitySummary(), result.unresolvedGaps(), result.explanations());
        }
    }
    public record GenerationRunList(List<GenerationRunView> items, PageMeta page) { }
    public record GenerationRunView(Long id, Long rosterVersionId, int runNumber, String algorithmVersion,
                                    String policyVersion, String status, String feasibilitySummary) {
        static GenerationRunView from(GenerationRun run) {
            return new GenerationRunView(run.getId(), run.getRosterVersionId(), run.getRunNumber(),
                    run.getAlgorithmVersion(), run.getPolicyVersion(), run.getStatus().name(), run.getFeasibilitySummary());
        }
    }
    public record PageMeta(int number, int size, long totalElements, int totalPages) {
        static PageMeta from(Page<?> page) {
            return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }
}
