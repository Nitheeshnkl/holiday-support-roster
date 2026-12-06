package com.holidayroster.calendar.web;

import com.holidayroster.calendar.application.CalendarService;
import com.holidayroster.calendar.domain.Holiday;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping({"/api/v1/holidays", "/api/v2/holidays"})
public class HolidayController {
    private final CalendarService service;

    public HolidayController(CalendarService service) {
        this.service = service;
    }

    @GetMapping
    public HolidayList list(
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
            Authentication authentication) {
        Page<Holiday> result = service.list(fromDate, toDate, page, pageSize, authentication);
        java.util.Map<Long, CalendarService.PeriodLink> links = service.linkedRosterPeriods(
                result.getContent().stream().map(Holiday::getId).toList());
        return new HolidayList(result.getContent().stream()
                .map(holiday -> {
                    CalendarService.PeriodLink link = links.get(holiday.getId());
                    return HolidayView.from(holiday,
                            service.assignedEmployeeNames(holiday.getId(), authentication),
                            link == null ? null : link.rosterPeriodId(),
                            link == null ? null : link.rosterPeriodCode());
                })
                .toList(), PageMeta.from(result));
    }

    @GetMapping("/recurring")
    public RecurringHolidayList recurring(
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            Authentication authentication) {
        java.time.LocalDate from = fromDate == null
                ? java.time.LocalDate.now().minusYears(1) : fromDate;
        java.time.LocalDate to = toDate == null
                ? java.time.LocalDate.now().plusYears(2) : toDate;
        if (to.isBefore(from)) {
            throw new com.holidayroster.organization.application.OrganizationService.OrganizationValidationException(
                    "toDate must not precede fromDate.");
        }
        java.util.List<RecurringHolidayView> items = new java.util.ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            if (com.holidayroster.calendar.application.RecurringHolidayPolicy.isRecurringHoliday(date)) {
                items.add(new RecurringHolidayView(date,
                        com.holidayroster.calendar.application.RecurringHolidayPolicy.classification(date)));
            }
        }
        return new RecurringHolidayList(items);
    }

    @GetMapping("/{id}")
    public ResponseEntity<HolidayView> getById(@PathVariable long id, Authentication authentication) {
        Holiday holiday = service.getById(id, authentication);
        return ResponseEntity.ok().eTag("\"" + holiday.getRowVersion() + "\"")
                .body(HolidayView.from(holiday,
                        service.assignedEmployeeNames(holiday.getId(), authentication)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HolidayView create(@Valid @RequestBody HolidayInput input, Authentication authentication) {
        Holiday.Status status = parseStatus(input.status(), Holiday.Status.ACTIVE);
        Holiday holiday = service.create(input.name(), input.description(), input.category(),
                input.holidayDate(), input.primaryCount(), input.standbyCount(),
                input.dutyWindowStart(), input.dutyWindowEnd(), status,
                input.assignmentMode(), input.assignmentTeamId(), input.manualEmployeeIds(), authentication);
        return HolidayView.from(holiday,
                service.assignedEmployeeNames(holiday.getId(), authentication));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<HolidayView> update(
            @PathVariable long id,
            @RequestHeader("If-Match") String ifMatch,
            @Valid @RequestBody HolidayInput input,
            Authentication authentication) {
        Holiday.Status status = parseStatus(input.status(), null);
        Holiday holiday = service.update(id, ifMatch, input.name(), input.description(), input.category(),
                input.holidayDate(), input.primaryCount(), input.standbyCount(),
                input.dutyWindowStart(), input.dutyWindowEnd(), status,
                input.assignmentMode(), input.assignmentTeamId(), input.manualEmployeeIds(), authentication);
        return ResponseEntity.ok().eTag("\"" + holiday.getRowVersion() + "\"")
                .body(HolidayView.from(holiday,
                        service.assignedEmployeeNames(holiday.getId(), authentication)));
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id,
            @RequestHeader("If-Match") String ifMatch,
            Authentication authentication) {
        service.delete(id, ifMatch, authentication);
    }

    @GetMapping(value = "/import-template", produces = "text/csv")
    public ResponseEntity<String> importTemplate(Authentication authentication) {
        // Template access is intentionally a calendar read; commit and preview are Admin-only.
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"holiday_import_template.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
                .body(service.importTemplateCsv());
    }

    @PostMapping("/import/preview")
    public CalendarService.BulkImportPreview previewImport(
            @Valid @RequestBody BulkImportRequest request,
            Authentication authentication) {
        return service.previewBulkImport(request.csvContent(), authentication);
    }

    @PostMapping("/import/commit")
    @ResponseStatus(HttpStatus.CREATED)
    public CalendarService.BulkImportResult commitImport(
            @Valid @RequestBody BulkImportCommitRequest request,
            Authentication authentication) {
        return service.commitBulkImport(request.csvContent(), request.duplicateMode(), authentication);
    }

    private static Holiday.Status parseStatus(String raw, Holiday.Status fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        return Holiday.Status.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
    }

    public record HolidayInput(
            @NotBlank @Size(max = 160) String name,
            @NotNull LocalDate holidayDate,
            @Min(1) int primaryCount,
            @Min(0) int standbyCount,
            LocalDateTime dutyWindowStart,
            LocalDateTime dutyWindowEnd,
            @Size(max = 500) String description,
            @Size(max = 60) String category,
            String status,
            String assignmentMode,
            Long assignmentTeamId,
            java.util.List<Long> manualEmployeeIds) { }

    public record BulkImportRequest(@NotBlank String csvContent) { }

    public record BulkImportCommitRequest(@NotBlank String csvContent, String duplicateMode) { }

    public record HolidayView(
            Long id,
            String name,
            String description,
            String category,
            LocalDate holidayDate,
            String recurringClassification,
            int primaryCount,
            int standbyCount,
            LocalDateTime dutyWindowStart,
            LocalDateTime dutyWindowEnd,
            String status,
            java.util.List<String> assignedEmployeeNames,
            long rowVersion,
            Long rosterPeriodId,
            String rosterPeriodCode) {
        static HolidayView from(Holiday holiday, java.util.List<String> assignedEmployeeNames) {
            return from(holiday, assignedEmployeeNames, null, null);
        }

        static HolidayView from(Holiday holiday, java.util.List<String> assignedEmployeeNames,
                                Long rosterPeriodId, String rosterPeriodCode) {
            return new HolidayView(holiday.getId(), holiday.getName(), holiday.getDescription(),
                    holiday.getCategory(), holiday.getHolidayDate(),
                    com.holidayroster.calendar.application.RecurringHolidayPolicy.classification(holiday.getHolidayDate()),
                    holiday.getPrimaryCount(),
                    holiday.getStandbyCount(), holiday.getDutyWindowStart(), holiday.getDutyWindowEnd(),
                    holiday.getStatus().name(), assignedEmployeeNames, holiday.getRowVersion(),
                    rosterPeriodId, rosterPeriodCode);
        }
    }

    public record HolidayList(List<HolidayView> items, PageMeta page) { }
    public record RecurringHolidayView(LocalDate holidayDate, String classification) { }
    public record RecurringHolidayList(List<RecurringHolidayView> items) { }

    public record PageMeta(int number, int size, long totalElements, int totalPages) {
        static PageMeta from(Page<?> page) {
            return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }
}
