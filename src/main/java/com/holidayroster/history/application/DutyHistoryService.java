package com.holidayroster.history.application;

import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.application.OrganizationBusinessDatePolicy;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
public class DutyHistoryService {
    private final JdbcTemplate jdbc;
    private final OrganizationAuthorization authorization;
    private final OrganizationBusinessDatePolicy businessDates;

    public DutyHistoryService(JdbcTemplate jdbc, OrganizationAuthorization authorization,
            OrganizationBusinessDatePolicy businessDates) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.businessDates = businessDates;
    }

    public DutyHistoryPage list(Long requestedEmployeeId, LocalDate fromDate, LocalDate toDate,
                                Dimension dimension, int page, int pageSize, Authentication actor) {
        if (!authorization.hasPermission(actor, "DUTY.REPORT.READ")) {
            throw new AccessDeniedException("Duty history permission is required.");
        }
        if (fromDate != null && toDate != null && toDate.isBefore(fromDate)) {
            throw new OrganizationService.OrganizationValidationException("toDate must be on or after fromDate.");
        }
        boolean organization = authorization.isOrganizationScoped(actor);
        Long ownEmployeeId = authorization.ownEmployeeId(actor);
        List<Long> teamIds = authorization.teamScopes(actor).stream().sorted().toList();
        if (!organization && ownEmployeeId == null && teamIds.isEmpty()) {
            throw new AccessDeniedException("Duty history resource scope is required.");
        }
        if (!organization && requestedEmployeeId != null && !requestedEmployeeId.equals(ownEmployeeId)
                && teamIds.isEmpty()) {
            throw new OrganizationService.OrganizationNotFound("Duty history not found.");
        }
        String statusColumn = dimension == Dimension.REPLACED_ASSIGNMENT
                ? "case when a.assignment_status='REPLACED' or exists (select 1 from assignment_change ac " +
                "where ac.prior_assignment_id=a.id and ac.change_type='REPLACEMENT') " +
                "then 'REPLACED' else a.assignment_status end"
                : "a.assignment_status";
        String from = dimension == Dimension.STANDBY_ACTIVATION
                ? "select sa.id as standbyActivationId, sa.standby_assignment_id as standbyAssignmentId, " +
                "sa.primary_assignment_id as primaryAssignmentId, sa.activated_for_employee_id as employeeId, " +
                "coalesce(e.legacy_display_name, concat(e.first_name, ' ', e.last_name)) as employeeDisplayName, h.id as holidayId, " +
                "coalesce(rhs.holiday_name_snapshot, h.holiday_name) as holidayName, " +
                "coalesce(rhs.holiday_date_snapshot, h.holiday_date) as holidayDate, " +
                "sa.activation_status as status, sa.activation_reason as reason, sa.activated_at_utc as occurredAtUtc " +
                "from standby_activation sa join assignment pa on pa.id=sa.primary_assignment_id " +
                "join holiday h on h.id=pa.holiday_id " +
                "left join roster_holiday_requirement_snapshot rhs " +
                "on rhs.roster_version_id=pa.roster_version_id and rhs.holiday_id=pa.holiday_id " +
                "join employee e on e.id=sa.activated_for_employee_id "
                : "select a.id as assignmentId, a.roster_version_id as rosterVersionId, a.holiday_id as holidayId, " +
                "coalesce(rhs.holiday_name_snapshot, h.holiday_name) as holidayName, " +
                "coalesce(rhs.holiday_date_snapshot, h.holiday_date) as holidayDate, a.employee_id as employeeId, " +
                "coalesce(e.legacy_display_name, concat(e.first_name, ' ', e.last_name)) as employeeDisplayName, s.slot_type as slotType, " +
                "s.slot_number as slotNumber, a.assignment_origin as origin, " + statusColumn + " as status, " +
                "a.assignment_reason as reason, ac.id as assignmentChangeId, ac.change_type as changeType, " +
                "ac.prior_assignment_id as priorAssignmentId, ac.new_assignment_id as newAssignmentId, " +
                "ac.replacement_request_id as replacementRequestId, " +
                "ac.changed_by_user_account_id as changedByUserAccountId, ac.change_reason as changeReason, " +
                "ac.effective_roster_version_id as effectiveRosterVersionId, ac.changed_at_utc as changedAtUtc " +
                "from assignment a join roster_slot s on s.id=a.roster_slot_id " +
                "join roster_version v on v.id=a.roster_version_id join holiday h on h.id=a.holiday_id " +
                "left join roster_holiday_requirement_snapshot rhs " +
                "on rhs.roster_version_id=a.roster_version_id and rhs.holiday_id=a.holiday_id " +
                "join employee e on e.id=a.employee_id " +
                "left join assignment_change ac on ac.prior_assignment_id=a.id or ac.new_assignment_id=a.id ";
        String holidayDateColumn = "coalesce(rhs.holiday_date_snapshot, h.holiday_date)";
        String dateColumn = dimension == Dimension.STANDBY_ACTIVATION
                ? "date(sa.activated_at_utc)" : holidayDateColumn;
        String scopeEmployeeColumn = dimension == Dimension.STANDBY_ACTIVATION
                ? "sa.activated_for_employee_id" : "a.employee_id";
        StringBuilder where = new StringBuilder(" where 1=1 ");
        List<Object> parameters = new ArrayList<>();
        if (dimension != Dimension.STANDBY_ACTIVATION) {
            where.append(" and ").append(dimension.assignmentPredicate);
            if (dimension == Dimension.FUTURE_PUBLISHED_PRIMARY) {
                where.append(" and ").append(holidayDateColumn).append(" >= ?");
                parameters.add(businessDates.today());
            }
        } else {
            where.append(" and sa.activation_status='ACTIVATED'");
        }
        if (organization) {
            if (requestedEmployeeId != null) {
                where.append(" and ").append(scopeEmployeeColumn).append("=?");
                parameters.add(requestedEmployeeId);
            }
        } else {
            where.append(" and (");
            boolean hasScope = false;
            if (ownEmployeeId != null) {
                where.append(scopeEmployeeColumn).append("=?");
                parameters.add(ownEmployeeId);
                hasScope = true;
            }
            if (!teamIds.isEmpty()) {
                if (hasScope) where.append(" or ");
                where.append("exists (select 1 from team_membership tm where tm.employee_id=")
                        .append(scopeEmployeeColumn).append(" and tm.membership_status='ACTIVE' ")
                        .append("and tm.valid_from <= ").append(holidayDateColumn).append(' ')
                        .append("and (tm.valid_to is null or tm.valid_to >= ").append(holidayDateColumn).append(") ")
                        .append("and tm.team_id in (");
                appendPlaceholders(where, teamIds.size());
                where.append("))");
                parameters.addAll(teamIds);
            }
            where.append(")");
            if (requestedEmployeeId != null) {
                where.append(" and ").append(scopeEmployeeColumn).append("=?");
                parameters.add(requestedEmployeeId);
            }
        }
        if (fromDate != null) {
            where.append(" and ").append(dateColumn).append(">=?");
            parameters.add(fromDate);
        }
        if (toDate != null) {
            where.append(" and ").append(dateColumn).append("<=?");
            parameters.add(toDate);
        }
        String fromSql = from + where;
        String orderBy = dimension == Dimension.STANDBY_ACTIVATION
                ? " order by sa.activated_at_utc desc, sa.id desc"
                : " order by " + holidayDateColumn + " desc, a.id desc";
        String countSql = dimension == Dimension.STANDBY_ACTIVATION
                ? "select count(*) from standby_activation sa join assignment pa on pa.id=sa.primary_assignment_id join holiday h on h.id=pa.holiday_id left join roster_holiday_requirement_snapshot rhs on rhs.roster_version_id=pa.roster_version_id and rhs.holiday_id=pa.holiday_id join employee e on e.id=sa.activated_for_employee_id " + where
                : "select count(distinct a.id) from assignment a join roster_slot s on s.id=a.roster_slot_id join roster_version v on v.id=a.roster_version_id join holiday h on h.id=a.holiday_id left join roster_holiday_requirement_snapshot rhs on rhs.roster_version_id=a.roster_version_id and rhs.holiday_id=a.holiday_id join employee e on e.id=a.employee_id left join assignment_change ac on ac.prior_assignment_id=a.id or ac.new_assignment_id=a.id " + where;
        List<Object> pagedParameters = new ArrayList<>(parameters);
        pagedParameters.add(pageSize);
        pagedParameters.add((long) page * pageSize);
        List<Map<String, Object>> results = jdbc.queryForList(fromSql + orderBy + " limit ? offset ?",
                pagedParameters.toArray());
        for (Map<String, Object> row : results) {
            Object hd = row.get("holidayDate");
            if (hd instanceof java.sql.Date sqlDate) {
                row.put("holidayDate", sqlDate.toLocalDate());
            } else if (hd instanceof java.time.LocalDateTime ldt) {
                row.put("holidayDate", ldt.toLocalDate());
            }
        }
        Long total = jdbc.queryForObject(countSql, Long.class, parameters.toArray());
        return new DutyHistoryPage(dimension.name(), results,
                new PageMeta(page, pageSize, total == null ? 0 : total,
                        total == null || total == 0 ? 0 : (int) Math.ceil((double) total / pageSize)));
    }

    private static void appendPlaceholders(StringBuilder sql, int count) {
        for (int i = 0; i < count; i++) {
            if (i > 0) sql.append(',');
            sql.append('?');
        }
    }

    public enum Dimension {
        EFFECTIVE_PUBLISHED_PRIMARY_CREDIT("v.version_status='PUBLISHED' and s.slot_type='PRIMARY'"),
        FUTURE_PUBLISHED_PRIMARY("v.version_status='PUBLISHED' and a.assignment_status='PUBLISHED' and s.slot_type='PRIMARY' " +
                "and not exists (select 1 from replacement_request rr where rr.original_assignment_id=a.id " +
                "and rr.request_status in ('SUBMITTED','AWAITING_MANAGER_DECISION','UNRESOLVED_STAFFING_GAP'))"),
        STANDBY_ASSIGNMENT("v.version_status='PUBLISHED' and s.slot_type='STANDBY'"),
        STANDBY_ACTIVATION(""),
        DRAFT_ASSIGNMENT("v.version_status in ('DRAFT','REVIEWED')"),
        REPLACED_ASSIGNMENT("(a.assignment_status='REPLACED' or exists (select 1 from assignment_change ac " +
                "where ac.prior_assignment_id=a.id and ac.change_type='REPLACEMENT'))"),
        CANCELLED_ASSIGNMENT("a.assignment_status='CANCELLED'");

        private final String assignmentPredicate;
        Dimension(String assignmentPredicate) { this.assignmentPredicate = assignmentPredicate; }
    }

    public record PageMeta(int number, int size, long totalElements, int totalPages) { }
    public record DutyHistoryPage(String dimension, List<Map<String, Object>> items, PageMeta page) { }
}
