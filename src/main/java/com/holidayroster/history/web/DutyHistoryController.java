package com.holidayroster.history.web;

import com.holidayroster.history.application.DutyHistoryService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
public class DutyHistoryController {
    private final DutyHistoryService service;

    public DutyHistoryController(DutyHistoryService service) {
        this.service = service;
    }

    @GetMapping({"/api/v1/duty-history", "/api/v2/duty-history"})
    public DutyHistoryService.DutyHistoryPage history(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam DutyHistoryService.Dimension dimension,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
            Authentication authentication) {
        return service.list(employeeId, fromDate, toDate, dimension, page, pageSize, authentication);
    }
}
