package com.holidayroster.calendar.application;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.calendar.domain.Holiday;
import com.holidayroster.calendar.infrastructure.HolidayRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CalendarService {
    private static final LocalDate MIN_MYSQL_DATE = LocalDate.of(1900, 1, 1);
    private static final LocalDate MAX_MYSQL_DATE = LocalDate.of(2100, 12, 31);

    private final HolidayRepository holidays;
    private final EmployeeRepository employees;
    private final OrganizationAuthorization authorization;
    private final Clock clock;
    private org.springframework.jdbc.core.JdbcTemplate jdbc;
    private AuditEventRepository audit;
    private UserAccountRepository accounts;
    private com.holidayroster.roster.application.RosterService rosterService;

    public CalendarService(HolidayRepository holidays, EmployeeRepository employees,
            OrganizationAuthorization authorization, Clock clock) {
        this.holidays = holidays;
        this.employees = employees;
        this.authorization = authorization;
        this.clock = clock;
    }

    @Autowired(required = false)
    public void setAuditSupport(AuditEventRepository audit, UserAccountRepository accounts) {
        this.audit = audit;
        this.accounts = accounts;
    }

    @Autowired(required = false)
    public void setRosterSupport(com.holidayroster.roster.application.RosterService rosterService) {
        this.rosterService = rosterService;
    }
    @Autowired(required = false)
    public void setJdbc(org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Page<Holiday> list(LocalDate from, LocalDate to, int page, int size, Authentication caller) {
        if (!authorization.hasPermission(caller, "CALENDAR.READ")) {
            throw new AccessDeniedException("Calendar read permission is required.");
        }
        return holidays.findByHolidayDateBetweenOrderByHolidayDate(
                from == null ? MIN_MYSQL_DATE : from,
                to == null ? MAX_MYSQL_DATE : to,
                PageRequest.of(page, size));
    }

    public record PeriodLink(Long rosterPeriodId, String rosterPeriodCode) { }

    @Transactional(readOnly = true)
    public Map<Long, PeriodLink> linkedRosterPeriods(java.util.Collection<Long> holidayIds) {
        if (jdbc == null || holidayIds == null || holidayIds.isEmpty()) return Map.of();
        String placeholders = holidayIds.stream().map(ignored -> "?").collect(java.util.stream.Collectors.joining(","));
        List<Map<String, Object>> rows = jdbc.queryForList("""
                select rph.holiday_id, rp.id as period_id, rp.period_code
                from roster_period_holiday rph
                join roster_period rp on rp.id = rph.roster_period_id
                where rph.holiday_id in (""" + placeholders + ") order by rph.id asc", holidayIds.toArray());
        Map<Long, PeriodLink> out = new HashMap<>();
        for (Map<String, Object> row : rows) {
            Long hid = ((Number) row.get("holiday_id")).longValue();
            out.putIfAbsent(hid, new PeriodLink(
                    ((Number) row.get("period_id")).longValue(),
                    String.valueOf(row.get("period_code"))));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public Holiday getById(long id, Authentication caller) {
        if (!authorization.hasPermission(caller, "CALENDAR.READ")) {
            throw new AccessDeniedException("Calendar read permission is required.");
        }
        return holidays.findById(id).orElseThrow(() -> notFound("Holiday not found."));
    }

    @Transactional
    public Holiday create(String name, LocalDate date, int primary, int standby,
            LocalDateTime start, LocalDateTime end, Authentication caller) {
        return create(name, null, null, date, primary, standby, start, end, Holiday.Status.ACTIVE, caller);
    }

    @Transactional
    public Holiday create(String name, String description, String category, LocalDate date,
            int primary, int standby, LocalDateTime start, LocalDateTime end,
            Holiday.Status status, Authentication caller) {
        return create(name, description, category, date, primary, standby, start, end,
                status, null, null, caller);
    }

    @Transactional
    public Holiday create(String name, String description, String category, LocalDate date,
            int primary, int standby, LocalDateTime start, LocalDateTime end,
            Holiday.Status status, String assignmentMode, java.util.List<Long> manualEmployeeIds,
            Authentication caller) {
        return create(name, description, category, date, primary, standby, start, end,
                status, assignmentMode, null, manualEmployeeIds, caller);
    }

    @Transactional
    public Holiday create(String name, String description, String category, LocalDate date,
            int primary, int standby, LocalDateTime start, LocalDateTime end,
            Holiday.Status status, String assignmentMode, Long assignmentTeamId,
            java.util.List<Long> manualEmployeeIds, Authentication caller) {
        requireManage(caller);
        verifyCapacity(date, primary, standby);
        if (holidays.existsByHolidayDateAndIdNot(date, -1L)) {
            throw conflict("Holiday date already exists.");
        }
        try {
            Holiday saved = holidays.save(new Holiday(name, description, category, date, primary, standby,
                    start, end, status == null ? Holiday.Status.ACTIVE : status, Instant.now(clock)));
            auditHoliday("HOLIDAY_CREATED", saved.getId(), null,
                    "name=" + saved.getName() + ";date=" + saved.getHolidayDate(), caller);
            rerunPublishedRoster(caller, saved.getId(), assignmentMode, assignmentTeamId, manualEmployeeIds);
            return saved;
        } catch (IllegalArgumentException exception) {
            throw new OrganizationService.OrganizationValidationException(exception.getMessage());
        }
    }

    @Transactional
    public Holiday update(long id, String ifMatch, String name, LocalDate date, int primary, int standby,
            LocalDateTime start, LocalDateTime end, Authentication caller) {
        return update(id, ifMatch, name, null, null, date, primary, standby, start, end, null, caller);
    }

    @Transactional
    public Holiday update(long id, String ifMatch, String name, String description, String category,
            LocalDate date, int primary, int standby, LocalDateTime start, LocalDateTime end,
            Holiday.Status status, Authentication caller) {
        return update(id, ifMatch, name, description, category, date, primary, standby,
                start, end, status, null, null, caller);
    }

    @Transactional
    public Holiday update(long id, String ifMatch, String name, String description, String category,
            LocalDate date, int primary, int standby, LocalDateTime start, LocalDateTime end,
            Holiday.Status status, String assignmentMode, java.util.List<Long> manualEmployeeIds,
            Authentication caller) {
        return update(id, ifMatch, name, description, category, date, primary, standby,
                start, end, status, assignmentMode, null, manualEmployeeIds, caller);
    }

    @Transactional
    public Holiday update(long id, String ifMatch, String name, String description, String category,
            LocalDate date, int primary, int standby, LocalDateTime start, LocalDateTime end,
            Holiday.Status status, String assignmentMode, Long assignmentTeamId,
            java.util.List<Long> manualEmployeeIds, Authentication caller) {
        requireManage(caller);
        verifyCapacity(date, primary, standby);
        Holiday holiday = holidays.findByIdForUpdate(id).orElseThrow(() -> notFound("Holiday not found."));
        version(ifMatch, holiday.getRowVersion());
        if (holidays.existsByHolidayDateAndIdNot(date, id)) {
            throw conflict("Holiday date already exists.");
        }
        String before = "name=" + holiday.getName() + ";date=" + holiday.getHolidayDate() + ";status=" + holiday.getStatus();
        try {
            holiday.update(name, description != null ? description : holiday.getDescription(),
                    category != null ? category : holiday.getCategory(), date, primary, standby,
                    start, end, status, Instant.now(clock));
        } catch (IllegalArgumentException exception) {
            throw new OrganizationService.OrganizationValidationException(exception.getMessage());
        }
        auditHoliday("HOLIDAY_UPDATED", holiday.getId(), before,
                "name=" + holiday.getName() + ";date=" + holiday.getHolidayDate() + ";status=" + holiday.getStatus(), caller);
        rerunPublishedRoster(caller, holiday.getId(), assignmentMode, assignmentTeamId, manualEmployeeIds);
        return holiday;
    }

    @Transactional
    public void delete(long id, String ifMatch, Authentication caller) {
        requireManage(caller);
        Holiday holiday = holidays.findByIdForUpdate(id)
                .orElseThrow(() -> notFound("Holiday not found."));
        version(ifMatch, holiday.getRowVersion());
        String before = "name=" + holiday.getName() + ";date=" + holiday.getHolidayDate()
                + ";status=" + holiday.getStatus();
        holiday.update(holiday.getName(), holiday.getDescription(), holiday.getCategory(),
                holiday.getHolidayDate(), holiday.getPrimaryCount(), holiday.getStandbyCount(),
                holiday.getDutyWindowStart(), holiday.getDutyWindowEnd(),
                Holiday.Status.CANCELLED, Instant.now(clock));
        holidays.save(holiday);
        auditHoliday("HOLIDAY_DELETED", holiday.getId(), before,
                "status=CANCELLED", caller);
        rerunPublishedRoster(caller);
    }

    public String importTemplateCsv() {
        return "holiday_name,holiday_date,description,category,primary_required,standby_required,status\n"
                + "New Year's Day,2027-01-01,Annual New Year public holiday,PUBLIC,1,1,ACTIVE\n"
                + "Republic Day,2027-01-26,National holiday,PUBLIC,1,1,ACTIVE\n";
    }

    @Transactional(readOnly = true)
    public BulkImportPreview previewBulkImport(String csvContent, Authentication caller) {
        requireAdmin(caller);
        List<ParsedHolidayRow> parsed = parseAndValidateCsv(csvContent);
        int valid = (int) parsed.stream().filter(r -> "VALID".equals(r.validationStatus())).count();
        int duplicates = (int) parsed.stream().filter(r -> "DUPLICATE".equals(r.validationStatus())).count();
        int invalid = (int) parsed.stream().filter(r -> "INVALID".equals(r.validationStatus())).count();
        return new BulkImportPreview(parsed.size(), valid, duplicates, invalid, parsed);
    }

    @Transactional
    public BulkImportResult commitBulkImport(String csvContent, String duplicateMode, Authentication caller) {
        requireAdmin(caller);
        String mode = (duplicateMode == null || duplicateMode.isBlank()) ? "SKIP" : duplicateMode.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("SKIP", "UPDATE_EXISTING").contains(mode)) {
            throw new OrganizationService.OrganizationValidationException("duplicateMode must be SKIP or UPDATE_EXISTING.");
        }
        List<ParsedHolidayRow> parsed = parseAndValidateCsv(csvContent);
        int created = 0;
        int updated = 0;
        int skipped = 0;
        int failed = 0;
        List<Long> createdIds = new ArrayList<>();
        List<BulkImportError> errors = new ArrayList<>();
        Instant now = Instant.now(clock);

        for (ParsedHolidayRow row : parsed) {
            if ("INVALID".equals(row.validationStatus())) {
                failed++;
                errors.add(new BulkImportError(row.rowNumber(), row.holidayName(), row.holidayDateRaw(), row.message()));
                continue;
            }
            if ("DUPLICATE".equals(row.validationStatus())) {
                if ("SKIP".equals(mode) || row.existingHolidayId() == null) {
                    skipped++;
                    continue;
                }
                Holiday existing = holidays.findByIdForUpdate(row.existingHolidayId()).orElse(null);
                if (existing == null) {
                    skipped++;
                    continue;
                }
                try {
                    verifyCapacity(row.holidayDate(), row.primaryRequired(), row.standbyRequired());
                    existing.update(row.holidayName(), row.description(), row.category(),
                            row.holidayDate(), row.primaryRequired(), row.standbyRequired(),
                            existing.getDutyWindowStart(), existing.getDutyWindowEnd(),
                            Holiday.Status.valueOf(row.status()), now);
                    updated++;
                } catch (RuntimeException ex) {
                    failed++;
                    errors.add(new BulkImportError(row.rowNumber(), row.holidayName(), row.holidayDateRaw(), ex.getMessage()));
                }
                continue;
            }

            try {
                verifyCapacity(row.holidayDate(), row.primaryRequired(), row.standbyRequired());
                Holiday saved = holidays.save(new Holiday(row.holidayName(), row.description(), row.category(),
                        row.holidayDate(), row.primaryRequired(), row.standbyRequired(),
                        null, null, Holiday.Status.valueOf(row.status()), now));
                created++;
                createdIds.add(saved.getId());
            } catch (RuntimeException ex) {
                failed++;
                errors.add(new BulkImportError(row.rowNumber(), row.holidayName(), row.holidayDateRaw(), ex.getMessage()));
            }
        }

        auditHoliday("HOLIDAY_BULK_IMPORTED", null, null,
                "created=" + created + ";updated=" + updated + ";skipped=" + skipped + ";failed=" + failed, caller);
        if (created > 0 || updated > 0) {
            rerunPublishedRoster(caller);
        }

        String errorCsv = buildSafeErrorReportCsv(errors);
        return new BulkImportResult(created, updated, skipped, failed, createdIds, errors, errorCsv);
    }

    private List<ParsedHolidayRow> parseAndValidateCsv(String csvContent) {
        if (csvContent == null || csvContent.isBlank()) {
            throw new OrganizationService.OrganizationValidationException("CSV content is required.");
        }
        List<String> lines = csvContent.replace("\r\n", "\n").replace("\r", "\n").lines()
                .filter(l -> !l.isBlank()).toList();
        if (lines.size() < 2) {
            throw new OrganizationService.OrganizationValidationException("CSV must include a header row and at least one holiday row.");
        }
        if (lines.size() > 5001) {
            throw new OrganizationService.OrganizationValidationException(
                    "CSV contains more than 5000 rows; split the file into smaller imports.");
        }
        List<String> headers = parseCsvLine(lines.getFirst()).stream()
                .map(h -> h.trim().toLowerCase(Locale.ROOT)).toList();
        Map<String, Integer> col = new HashMap<>();
        for (int i = 0; i < headers.size(); i++) col.put(headers.get(i), i);
        if (!col.containsKey("holiday_name") || !col.containsKey("holiday_date")
                || !col.containsKey("primary_required") || !col.containsKey("standby_required")) {
            throw new OrganizationService.OrganizationValidationException(
                    "Missing required CSV headers: holiday_name, holiday_date, primary_required, standby_required.");
        }

        Set<LocalDate> candidateDates = new HashSet<>();
        for (int i = 1; i < lines.size(); i++) {
            try {
                candidateDates.add(LocalDate.parse(getCol(parseCsvLine(lines.get(i)), col.get("holiday_date"))));
            } catch (DateTimeParseException ignored) {
                // Invalid dates are reported with their row validation details below.
            }
        }
        Map<LocalDate, Holiday> existingByDate = new HashMap<>();
        if (!candidateDates.isEmpty()) {
            holidays.findByHolidayDateIn(candidateDates)
                    .forEach(holiday -> existingByDate.put(holiday.getHolidayDate(), holiday));
        }

        Set<LocalDate> seenDatesInFile = new HashSet<>();
        List<ParsedHolidayRow> rows = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            int rowNumber = i + 1;
            List<String> vals = parseCsvLine(lines.get(i));
            String name = getCol(vals, col.get("holiday_name"));
            String dateRaw = getCol(vals, col.get("holiday_date"));
            String desc = col.containsKey("description") ? getCol(vals, col.get("description")) : "";
            String cat = col.containsKey("category") ? getCol(vals, col.get("category")) : "";
            String primaryRaw = getCol(vals, col.get("primary_required"));
            String standbyRaw = getCol(vals, col.get("standby_required"));
            String statusRaw = col.containsKey("status") ? getCol(vals, col.get("status")) : "ACTIVE";
            if (statusRaw.isBlank()) statusRaw = "ACTIVE";

            List<String> errs = new ArrayList<>();
            if (name.isBlank() || name.length() > 160) errs.add("holiday_name is required (max 160 chars)");
            LocalDate parsedDate = null;
            try {
                parsedDate = LocalDate.parse(dateRaw.trim());
            } catch (DateTimeParseException ex) {
                errs.add("holiday_date must be YYYY-MM-DD");
            }
            int primary = 0;
            try {
                primary = Integer.parseInt(primaryRaw.trim());
                if (primary < 1) errs.add("primary_required must be >= 1");
            } catch (NumberFormatException ex) {
                errs.add("primary_required must be an integer");
            }
            int standby = 0;
            try {
                standby = Integer.parseInt(standbyRaw.trim());
                if (standby < 0) errs.add("standby_required must be >= 0");
            } catch (NumberFormatException ex) {
                errs.add("standby_required must be an integer");
            }
            String normStatus = statusRaw.trim().toUpperCase(Locale.ROOT);
            if (!Set.of("ACTIVE", "INACTIVE", "CANCELLED").contains(normStatus)) {
                errs.add("status must be ACTIVE, INACTIVE, or CANCELLED");
            }

            if (!errs.isEmpty()) {
                rows.add(new ParsedHolidayRow(rowNumber, name, dateRaw, parsedDate, desc, cat,
                        primary, standby, normStatus, "INVALID", String.join("; ", errs), null));
                continue;
            }
            if (!seenDatesInFile.add(parsedDate)) {
                rows.add(new ParsedHolidayRow(rowNumber, name, dateRaw, parsedDate, desc, cat,
                        primary, standby, normStatus, "DUPLICATE", "Duplicate holiday_date inside CSV file.", null));
                continue;
            }
            Holiday existing = existingByDate.get(parsedDate);
            if (existing != null) {
                rows.add(new ParsedHolidayRow(rowNumber, name, dateRaw, parsedDate, desc, cat,
                        primary, standby, normStatus, "DUPLICATE",
                        "Holiday already exists on " + parsedDate + " (" + existing.getName() + ").",
                        existing.getId()));
                continue;
            }
            rows.add(new ParsedHolidayRow(rowNumber, name, dateRaw, parsedDate, desc, cat,
                    primary, standby, normStatus, "VALID", "Ready to import.", null));
        }
        return rows;
    }

    private static List<String> parseCsvLine(String line) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                result.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        result.add(current.toString().trim());
        return result;
    }

    private static String getCol(List<String> row, Integer idx) {
        if (idx == null || idx < 0 || idx >= row.size()) return "";
        return row.get(idx) == null ? "" : row.get(idx).trim();
    }

    private static String buildSafeErrorReportCsv(List<BulkImportError> errors) {
        if (errors.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("row_number,holiday_name,holiday_date,error_message\n");
        for (BulkImportError err : errors) {
            sb.append(err.rowNumber()).append(',')
              .append(csvCell(err.holidayName())).append(',')
              .append(csvCell(err.holidayDate())).append(',')
              .append(csvCell(err.message())).append('\n');
        }
        return sb.toString();
    }

    private static String csvCell(String raw) {
        String s = raw == null ? "" : raw;
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private void auditHoliday(String action, Long targetId, String before, String after, Authentication caller) {
        if (audit == null || accounts == null || caller == null) return;
        accounts.findByUsernameIgnoreCase(caller.getName()).ifPresent(actor -> {
            LocalDateTime nowUtc = LocalDateTime.ofInstant(Instant.now(clock), ZoneOffset.UTC);
            audit.append(actor.getId(), "USER", action, "HOLIDAY", targetId, nowUtc, null, null,
                    before, after, "CALENDAR", nowUtc);
        });
    }

    private void verifyCapacity(LocalDate date, int primary, int standby) {
        if (date == null || primary + standby > employees.countActiveRotationEligibleOn(date)) {
            throw new OrganizationService.OrganizationValidationException("Requested staffing exceeds the active rotation-eligible employee pool.");
        }
    }

    private void requireManage(Authentication caller) {
        if (!authorization.hasOrganizationPermission(caller, "CALENDAR.MANAGE", false)) {
            throw new AccessDeniedException("Calendar management requires organization scope.");
        }
    }

    private void requireAdmin(Authentication caller) {
        boolean admin = caller != null && caller.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        if (!admin || !authorization.hasOrganizationPermission(caller, "CALENDAR.MANAGE", true)) {
            throw new AccessDeniedException("Bulk holiday upload requires organization-scoped Admin authority.");
        }
    }

    private void rerunPublishedRoster(Authentication caller) {
        if (rosterService == null) return;
        rosterService.rerunAndPublishAfterHolidayChange(caller);
    }

    @Transactional(readOnly = true)
    public java.util.List<String> assignedEmployeeNames(long holidayId, Authentication caller) {
        if (jdbc == null) return java.util.List.of();
        java.util.List<String> names = jdbc.queryForList("""
                select distinct coalesce(e.legacy_display_name,
                    concat(trim(coalesce(e.first_name, '')), ' ', trim(coalesce(e.last_name, ''))))
                from assignment a
                join roster_version v on v.id = a.roster_version_id
                join employee e on e.id = a.employee_id
                where a.holiday_id = ? and v.version_status = 'PUBLISHED'
                  and a.assignment_status = 'PUBLISHED'
                order by 1
                """, String.class, holidayId);
        if (!authorization.hasPermission(caller, "CALENDAR.READ")) return java.util.List.of();
        return names.stream().filter(Objects::nonNull).map(String::trim)
                .filter(value -> !value.isEmpty()).toList();
    }

    private void rerunPublishedRoster(Authentication caller, long holidayId,
            String assignmentMode, Long assignmentTeamId, java.util.List<Long> manualEmployeeIds) {
        if (rosterService == null) return;
        java.util.Map<Long, java.util.List<Long>> manual =
                "MANUAL".equalsIgnoreCase(assignmentMode) && manualEmployeeIds != null
                        ? java.util.Map.of(holidayId, manualEmployeeIds.stream().distinct().toList())
                        : java.util.Map.of();
        java.util.Map<Long, Long> manualTeams =
                "MANUAL".equalsIgnoreCase(assignmentMode) && assignmentTeamId != null
                        ? java.util.Map.of(holidayId, assignmentTeamId)
                        : java.util.Map.of();
        rosterService.rerunAndPublishAfterHolidayChange(caller, manual, manualTeams);
    }

    private static void version(String supplied, long actual) {
        if (supplied == null || !supplied.replace("\"", "").equals(Long.toString(actual))) {
            throw conflict("If-Match version is stale.");
        }
    }

    private static RuntimeException conflict(String message) { return new OrganizationService.InvalidOrganizationState(message); }
    private static RuntimeException notFound(String message) { return new OrganizationService.OrganizationNotFound(message); }

    public record ParsedHolidayRow(int rowNumber, String holidayName, String holidayDateRaw, LocalDate holidayDate,
            String description, String category, int primaryRequired, int standbyRequired, String status,
            String validationStatus, String message, Long existingHolidayId) { }

    public record BulkImportPreview(int totalRows, int validCount, int duplicateCount, int invalidCount,
            List<ParsedHolidayRow> rows) { }

    public record BulkImportError(int rowNumber, String holidayName, String holidayDate, String message) { }

    public record BulkImportResult(int createdCount, int updatedCount, int skippedCount, int failedCount,
            List<Long> createdIds, List<BulkImportError> errors, String errorReportCsv) { }
}
