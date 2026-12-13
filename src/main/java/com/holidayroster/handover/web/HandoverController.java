package com.holidayroster.handover.web;

import com.holidayroster.handover.application.HandoverService;
import com.holidayroster.handover.domain.HandoverItem;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@PreAuthorize("(hasRole('TEAM_LEAD') or hasRole('MEMBER')) and !hasRole('ADMIN') and !hasRole('MANAGER')")
public class HandoverController {
    private final HandoverService service;

    public HandoverController(HandoverService service) {
        this.service = service;
    }

    @GetMapping({"/api/v1/handover-reports", "/api/v2/handover-reports"})
    public HandoverList list(@RequestParam(required = false) Long assignmentId,
                             @RequestParam(defaultValue = "0") @Min(0) int page,
                             @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
                             Authentication authentication) {
        Page<HandoverService.HandoverView> result = service.list(assignmentId, page, pageSize, authentication);
        return new HandoverList(result.getContent(), PageMeta.from(result));
    }

    @PostMapping({"/api/v1/handover-reports", "/api/v2/handover-reports"})
    @ResponseStatus(HttpStatus.CREATED)
    public HandoverService.HandoverView create(@Valid @RequestBody HandoverInput input,
                                               Authentication authentication) {
        List<HandoverService.ItemInput> itemInputs = input.items() == null ? List.of()
                : input.items().stream().map(item -> new HandoverService.ItemInput(
                        item.itemType(), item.title(), item.content())).toList();
        return service.create(input.assignmentId(), input.supersedesHandoverReportId(), input.summary(),
                itemInputs, authentication);
    }

    @GetMapping({"/api/v1/handover-reports/{handoverId}", "/api/v2/handover-reports/{handoverId}"})
    public HandoverService.HandoverView get(@PathVariable long handoverId, Authentication authentication) {
        return service.get(handoverId, authentication);
    }

    public record HandoverInput(Long assignmentId, Long supersedesHandoverReportId,
                                @NotBlank @Size(max = 1000) String summary,
                                @Valid List<HandoverItemInput> items) { }
    public record HandoverItemInput(@NotNull HandoverItem.Type itemType,
                                    @NotBlank @Size(max = 160) String title,
                                    @NotBlank @Size(max = 4000) String content) { }
    public record HandoverList(List<HandoverService.HandoverView> items, PageMeta page) { }
    public record PageMeta(int number, int size, long totalElements, int totalPages) {
        static PageMeta from(Page<?> page) {
            return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }
}
