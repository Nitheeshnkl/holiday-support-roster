package com.holidayroster.replacement.web;

import com.holidayroster.replacement.application.ReplacementService;
import com.holidayroster.replacement.domain.ReplacementDecision;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
public class ReplacementController {
    private final ReplacementService service;

    public ReplacementController(ReplacementService service) {
        this.service = service;
    }

    @GetMapping({"/api/v1/replacement-requests", "/api/v2/replacement-requests"})
    public RequestList list(@RequestParam(required = false) String status,
                            @RequestParam(defaultValue = "0") @Min(0) int page,
                            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
                            Authentication actor) {
        Page<ReplacementService.RequestView> result = service.list(status, page, pageSize, actor);
        return new RequestList(result.getContent(), PageMeta.from(result));
    }

    @PostMapping({"/api/v1/replacement-requests", "/api/v2/replacement-requests"})
    @ResponseStatus(HttpStatus.CREATED)
    public ReplacementService.RequestView create(@Valid @RequestBody RequestInput input,
                                                 @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                 Authentication actor) {
        return service.create(input.originalAssignmentId(), input.reason(), idempotencyKey, actor);
    }

    @GetMapping({"/api/v1/replacement-requests/{requestId}/candidates",
            "/api/v2/replacement-requests/{requestId}/candidates"})
    @PreAuthorize("hasRole('MANAGER') and !hasRole('ADMIN') and !hasRole('TEAM_LEAD') and !hasRole('MEMBER')")
    public CandidateList candidates(@PathVariable long requestId,
                                    @RequestParam(defaultValue = "0") @Min(0) int page,
                                    @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
                                    Authentication actor) {
        Page<ReplacementService.CandidateView> result = service.candidates(requestId, page, pageSize, actor);
        return new CandidateList(result.getContent(), PageMeta.from(result));
    }

    @PostMapping({"/api/v1/replacement-requests/{requestId}/decision",
            "/api/v2/replacement-requests/{requestId}/decision"})
    @PreAuthorize("hasRole('MANAGER') and !hasRole('ADMIN') and !hasRole('TEAM_LEAD') and !hasRole('MEMBER')")
    public ReplacementService.RequestView decide(@PathVariable long requestId,
                                                 @Valid @RequestBody DecisionInput input,
                                                 @RequestHeader("If-Match") String ifMatch,
                                                 @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                 Authentication actor) {
        return service.decide(requestId, new ReplacementService.DecisionInput(
                input.decision(), input.replacementEmployeeId(), input.reason()),
                ifMatch, idempotencyKey, actor);
    }

    public record RequestInput(@NotNull Long originalAssignmentId,
                               @NotBlank @Size(max = 1000) String reason) { }
    public record DecisionInput(@NotNull ReplacementDecision.Value decision,
                                Long replacementEmployeeId,
                                @NotBlank @Size(max = 1000) String reason) { }
    public record RequestList(List<ReplacementService.RequestView> items, PageMeta page) { }
    public record CandidateList(List<ReplacementService.CandidateView> items, PageMeta page) { }
    public record PageMeta(int number, int size, long totalElements, int totalPages) {
        static PageMeta from(Page<?> page) {
            return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }
}
