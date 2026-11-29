package com.holidayroster.audit.web;

import com.holidayroster.audit.application.AuditQueryService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
public class AuditController {
    private final AuditQueryService service;

    public AuditController(AuditQueryService service) {
        this.service = service;
    }

    @GetMapping({"/api/v1/audit-events", "/api/v2/audit-events"})
    public AuditEventPage list(@RequestParam(required = false) LocalDate fromDate,
                               @RequestParam(required = false) LocalDate toDate,
                               @RequestParam(defaultValue = "0") @Min(0) int page,
                               @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
                               Authentication authentication) {
        Page<AuditQueryService.AuditEntry> results = service.list(fromDate, toDate, page, pageSize, authentication);
        return new AuditEventPage(results.getContent(), PageMeta.from(results));
    }

    public record AuditEventPage(List<AuditQueryService.AuditEntry> items, PageMeta page) { }
    public record PageMeta(int number, int size, long totalElements, int totalPages) {
        static PageMeta from(Page<?> page) {
            return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }
}
