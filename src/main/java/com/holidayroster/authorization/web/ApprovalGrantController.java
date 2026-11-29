package com.holidayroster.authorization.web;

import com.holidayroster.authorization.application.ApprovalGrantService;
import com.holidayroster.authorization.domain.ApprovalAuthorityGrant;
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
public class ApprovalGrantController {
    private final ApprovalGrantService service;

    public ApprovalGrantController(ApprovalGrantService service) {
        this.service = service;
    }

    @GetMapping({"/api/v1/authorization/approval-grants", "/api/v2/authorization/approval-grants"})
    public GrantList list(@RequestParam(defaultValue = "0") @Min(0) int page,
                          @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
                          Authentication actor) {
        Page<ApprovalGrantService.GrantView> result = service.list(page, pageSize, actor);
        return new GrantList(result.getContent(), PageMeta.from(result));
    }

    @PostMapping({"/api/v1/authorization/approval-grants", "/api/v2/authorization/approval-grants"})
    @ResponseStatus(HttpStatus.CREATED)
    public ApprovalGrantService.GrantView create(@Valid @RequestBody GrantInput input, Authentication actor) {
        return service.create(new ApprovalGrantService.CreateGrant(input.userAccountId(), input.scopeType(),
                input.scopeId(), input.validFrom(), input.validUntil(), input.reason()), actor);
    }

    @PostMapping({"/api/v1/authorization/approval-grants/{grantId}/revoke",
            "/api/v2/authorization/approval-grants/{grantId}/revoke"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable long grantId, @RequestHeader("If-Match") String ifMatch,
                       Authentication actor) {
        service.revoke(grantId, ifMatch, actor);
    }

    public record GrantInput(@NotNull Long userAccountId,
                             @NotNull ApprovalAuthorityGrant.ScopeType scopeType,
                             Long scopeId, @NotNull LocalDate validFrom, @NotNull LocalDate validUntil,
                             @NotBlank @Size(max = 1000) String reason) { }
    public record GrantList(List<ApprovalGrantService.GrantView> items, PageMeta page) { }
    public record PageMeta(int number, int size, long totalElements, int totalPages) {
        static PageMeta from(Page<?> page) {
            return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }
}
