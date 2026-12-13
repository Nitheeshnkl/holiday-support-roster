package com.holidayroster.organization.application;

import com.holidayroster.account.application.SessionRevoker;
import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.MembershipPolicy;
import com.holidayroster.organization.domain.Team;
import com.holidayroster.organization.domain.TeamLeadAssignment;
import com.holidayroster.organization.domain.TeamLeadAssignmentPolicy;
import com.holidayroster.organization.domain.TeamMembership;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.TeamLeadAssignmentRepository;
import com.holidayroster.organization.infrastructure.TeamMembershipRepository;
import com.holidayroster.organization.infrastructure.TeamRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Locale;
import java.time.format.DateTimeParseException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Organization administration use cases: employees, teams, effective-dated team memberships,
 * Team Lead appointments, role assignments, and bulk employee CSV import.
 *
 * <p>Permission and organization/team scope are enforced here as well as at controller boundaries.
 */
@Service
public class OrganizationService {
    private final TeamRepository teams;
    private final TeamMembershipRepository memberships;
    private final EmployeeRepository employees;
    private final TeamLeadAssignmentRepository teamLeads;
    private final UserAccountRepository accounts;
    private final AuditEventRepository audit;
    private final OrganizationAuthorization authorization;
    private final EntityManager entityManager;
    private final Clock clock;
    private final SessionRevoker sessionRevoker;
    private final BCryptPasswordEncoder passwordEncoder;
    private final OrganizationBusinessDatePolicy businessDates;
    private final SecureRandom secureRandom = new SecureRandom();

    public OrganizationService(TeamRepository teams, TeamMembershipRepository memberships,
            EmployeeRepository employees, TeamLeadAssignmentRepository teamLeads,
            UserAccountRepository accounts, AuditEventRepository audit,
            OrganizationAuthorization authorization, EntityManager entityManager, Clock clock) {
        this(teams, memberships, employees, teamLeads, accounts, audit, authorization,
                entityManager, clock, null, null,
                OrganizationBusinessDatePolicy.fixedForTest(clock, ZoneOffset.UTC));
    }

    @Autowired
    public OrganizationService(TeamRepository teams, TeamMembershipRepository memberships,
            EmployeeRepository employees, TeamLeadAssignmentRepository teamLeads,
            UserAccountRepository accounts, AuditEventRepository audit,
            OrganizationAuthorization authorization, EntityManager entityManager, Clock clock,
            SessionRevoker sessionRevoker, BCryptPasswordEncoder passwordEncoder,
            OrganizationBusinessDatePolicy businessDates) {
        this.teams = teams;
        this.memberships = memberships;
        this.employees = employees;
        this.teamLeads = teamLeads;
        this.accounts = accounts;
        this.audit = audit;
        this.authorization = authorization;
        this.entityManager = entityManager;
        this.clock = clock;
        this.sessionRevoker = sessionRevoker;
        this.passwordEncoder = passwordEncoder;
        this.businessDates = businessDates;
    }

    @Transactional(readOnly = true)
    public Map<Long, String> currentRoleCodes(List<Long> employeeIds) {
        if (entityManager == null || employeeIds == null || employeeIds.isEmpty()) return Map.of();
        LocalDate today = businessDates.today();
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery("""
                select ua.employee_id, r.role_code
                from user_account ua
                join user_role_assignment ura on ura.user_account_id = ua.id
                join app_role r on r.id = ura.role_id
                where ua.employee_id in (:ids)
                  and ura.valid_from <= :today
                  and (ura.valid_to is null or ura.valid_to >= :today)
                order by ura.id desc
                """)
                .setParameter("ids", employeeIds)
                .setParameter("today", today)
                .getResultList();
        Map<Long, String> out = new HashMap<>();
        for (Object[] row : rows) {
            Long empId = ((Number) row[0]).longValue();
            out.putIfAbsent(empId, String.valueOf(row[1]));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public Page<Employee> listEmployees(int page, int size, Boolean active, Authentication caller) {
        return listEmployees(page, size, active, null, null, caller);
    }

    @Transactional(readOnly = true)
    public Page<Employee> listEmployees(int page, int size, Boolean active, String search,
                                        Long teamId, Authentication caller) {
        PageRequest pageable = PageRequest.of(page, size);
        if (authorization.isOrganizationScoped(caller)) {
            if (teamId == null && (search == null || search.isBlank())) {
                return active == null ? employees.findAll(pageable)
                        : employees.findByStatus(active ? Employee.Status.ACTIVE : Employee.Status.INACTIVE, pageable);
            }
            Page<Employee> searched = employees.search(active,
                    search == null ? "" : search.trim(), pageable);
            if (teamId == null) return searched;
            LocalDate today = businessDates.today();
            Set<Long> visibleIds = memberships.findByTeamIdIn(Set.of(teamId)).stream()
                    .filter(m -> contains(m.getValidFrom(), m.getValidTo(), today))
                    .map(TeamMembership::getEmployeeId).collect(java.util.stream.Collectors.toSet());
            List<Employee> filtered = searched.getContent().stream()
                    .filter(e -> visibleIds.contains(e.getId())).toList();
            return slice(filtered, page, size);
        }
        Long ownId = authorization.ownEmployeeId(caller);
        Set<Long> scopedTeams = authorization.teamScopes(caller);
        if (ownId == null && scopedTeams.isEmpty()) throw new AccessDeniedException("No employee scope is granted.");
        List<Long> visibleIds = new ArrayList<>();
        if (ownId != null) visibleIds.add(ownId);
        if (!scopedTeams.isEmpty()) {
            LocalDate today = businessDates.today();
            memberships.findByTeamIdIn(scopedTeams).stream()
                    .filter(m -> contains(m.getValidFrom(), m.getValidTo(), today))
                    .map(TeamMembership::getEmployeeId).forEach(visibleIds::add);
        }
        List<Long> ids = visibleIds.stream().distinct().toList();
        List<Employee> matching = employees.findByIdIn(ids).stream()
                .filter(e -> active == null || (e.getStatus() == Employee.Status.ACTIVE) == active)
                .toList();
        return slice(matching, page, size);
    }

    @Transactional
    public Employee createEmployee(String code, String firstName, String lastName, String email,
            LocalDate employmentStart, LocalDate employmentEnd, LocalDate eligibleFrom,
            LocalDate eligibleTo, Authentication caller) {
        return createEmployee(code, firstName, lastName, email, employmentStart, employmentEnd,
                eligibleFrom, eligibleTo, "MEMBER", caller);
    }

    @Transactional
    public Employee createEmployee(String code, String firstName, String lastName, String email,
            LocalDate employmentStart, LocalDate employmentEnd, LocalDate eligibleFrom,
            LocalDate eligibleTo, String roleCode, Authentication caller) {
        requireOrg(caller, "ORG.USER.MANAGE", true);
        if (employees.existsByEmployeeCodeIgnoreCase(code.trim())) throw conflict("Employee code already exists.");
        if (employees.existsByWorkEmailIgnoreCase(email.trim())) throw conflict("Work email already exists.");
        String resolvedRole = (roleCode == null || roleCode.isBlank()) ? "MEMBER" : roleCode.trim().toUpperCase(java.util.Locale.ROOT);
        if (!java.util.Set.of("ADMIN", "MANAGER", "TEAM_LEAD", "MEMBER").contains(resolvedRole)) {
            throw validation("Role must be one of ADMIN, MANAGER, TEAM_LEAD, or MEMBER.");
        }
        LocalDate roleStart = employmentStart != null ? employmentStart : businessDates.today();
        Employee candidate;
        try {
            candidate = new Employee(code, firstName, lastName, email, employmentStart,
                    employmentEnd, eligibleFrom, eligibleTo, now());
        } catch (IllegalArgumentException exception) {
            throw validation(exception.getMessage());
        }
        Employee saved = employees.save(candidate);
        if (passwordEncoder != null) {
            byte[] secret = new byte[32];
            secureRandom.nextBytes(secret);
            accounts.save(new UserAccount(saved.getId(), saved.getEmployeeCode(),
                    saved.getWorkEmail(), passwordEncoder.encode(Base64.getUrlEncoder()
                            .withoutPadding().encodeToString(secret)), now()));
            int roleInserted = entityManager.createNativeQuery("""
                    insert into user_role_assignment
                        (user_account_id, role_id, valid_from, valid_to,
                         assigned_by_user_account_id, reason, created_at_utc)
                    select :accountId, r.id, :validFrom, :validTo, :actorId,
                           :reason, :createdAt
                    from app_role r where r.role_code = :roleCode
                    """).setParameter("accountId", accounts.findByEmployeeId(saved.getId())
                            .orElseThrow(() -> new IllegalStateException(
                                    "The employee account was not persisted.")).getId())
                    .setParameter("validFrom", roleStart)
                    .setParameter("validTo", employmentEnd)
                    .setParameter("actorId", actorId(caller))
                    .setParameter("reason", "Initial employee role: " + resolvedRole)
                    .setParameter("createdAt", LocalDateTime.ofInstant(now(), ZoneOffset.UTC))
                    .setParameter("roleCode", resolvedRole)
                    .executeUpdate();
            if (roleInserted != 1) {
                throw new IllegalStateException(
                        "The role " + resolvedRole + " is missing from the role catalogue.");
            }
        }
        audit("EMPLOYEE_CREATED", "EMPLOYEE", saved.getId(), null,
                "employeeCode=" + saved.getEmployeeCode() + ";role=" + resolvedRole, caller);
        return saved;
    }

    public String employeeImportTemplateCsv(Authentication caller) {
        requireOrg(caller, "ORG.USER.MANAGE", true);
        return "employee_code,first_name,last_name,email,role,team_code,team_lead_team_codes,employment_start_date,employment_end_date,status,rotation_eligible,rotation_start_date,rotation_end_date,team_membership_start_date,team_membership_end_date\n"
                + "EMP001,Alex,Example,alex@example.com,MEMBER,TEAM-A,,2026-01-01,,ACTIVE,true,2026-01-01,,,\n";
    }

    @Transactional(readOnly = true)
    public EmployeeBulkImportPreview previewEmployeeBulkImport(String csvContent, Authentication caller) {
        requireOrg(caller, "ORG.USER.MANAGE", true);
        List<EmployeeBulkImportRow> rows = parseEmployeeBulkImport(csvContent, caller);
        int valid = (int) rows.stream().filter(row -> "VALID".equals(row.validationStatus())).count();
        int duplicate = (int) rows.stream().filter(row -> "DUPLICATE".equals(row.validationStatus())).count();
        int invalid = (int) rows.stream().filter(row -> "INVALID".equals(row.validationStatus())).count();
        return new EmployeeBulkImportPreview(rows.size(), valid, duplicate, invalid, rows);
    }

    @Transactional
    public EmployeeBulkImportResult confirmEmployeeBulkImport(String csvContent, Authentication caller) {
        requireOrg(caller, "ORG.USER.MANAGE", true);
        List<EmployeeBulkImportRow> rows = parseEmployeeBulkImport(csvContent, caller);
        int created = 0;
        int skipped = 0;
        int failed = 0;
        List<EmployeeBulkImportError> errors = new ArrayList<>();
        for (EmployeeBulkImportRow row : rows) {
            if ("INVALID".equals(row.validationStatus())) {
                failed++;
                errors.add(new EmployeeBulkImportError(row.rowNumber(), row.employeeCode(),
                        row.message()));
                continue;
            }
            if ("DUPLICATE".equals(row.validationStatus())) {
                skipped++;
                continue;
            }
            try {
                LocalDate eligibleFrom = row.rotationEligible() ? row.rotationStartDate() : null;
                LocalDate eligibleTo = row.rotationEligible() ? row.rotationEndDate() : null;
                Employee createdEmployee = createEmployeeWithMembershipDates(
                        row.employeeCode(), row.firstName(), row.lastName(), row.email(),
                        row.employmentStartDate(), row.employmentEndDate(),
                        eligibleFrom, eligibleTo,
                        row.roleCode(), row.teamId(), row.teamLeadTeamIds(),
                        row.teamMembershipStartDate(), row.teamMembershipEndDate(), caller);
                if ("INACTIVE".equals(row.employmentStatus())) {
                    setEmployeeActive(createdEmployee.getId(), "\"" + createdEmployee.getRowVersion() + "\"",
                            false, caller);
                }
                created++;
            } catch (RuntimeException exception) {
                failed++;
                errors.add(new EmployeeBulkImportError(row.rowNumber(), row.employeeCode(),
                        exception.getMessage()));
            }
        }
        audit("EMPLOYEE_BULK_IMPORTED", "EMPLOYEE", null, null,
                "created=" + created + ";skipped=" + skipped + ";failed=" + failed, caller);
        return new EmployeeBulkImportResult(created, skipped, failed, errors);
    }

    private List<EmployeeBulkImportRow> parseEmployeeBulkImport(String csvContent, Authentication caller) {
        if (csvContent == null || csvContent.isBlank()) {
            throw validation("CSV content is required.");
        }
        List<String> lines = csvContent.replace("\r\n", "\n").replace("\r", "\n").lines()
                .filter(line -> !line.isBlank()).toList();
        if (lines.size() < 2) {
            throw validation("CSV must include a header row and at least one employee row.");
        }
        if (lines.size() > 5001) {
            throw validation("CSV contains more than 5000 rows; split the file into smaller imports.");
        }
        List<String> headers = parseCsvLine(lines.getFirst()).stream()
                .map(header -> header.trim().toLowerCase(Locale.ROOT)).toList();
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < headers.size(); i++) columns.put(headers.get(i), i);
        for (String required : List.of("employee_code", "first_name", "last_name", "email", "role")) {
            if (!columns.containsKey(required)) {
                throw validation("Missing required CSV header: " + required);
            }
        }

        List<List<String>> csvRows = lines.subList(1, lines.size()).stream()
                .map(OrganizationService::parseCsvLine).toList();
        Set<String> requestedCodes = new HashSet<>();
        Set<String> requestedEmails = new HashSet<>();
        Set<String> requestedTeamCodes = new HashSet<>();
        for (List<String> values : csvRows) {
            String code = csvValue(values, columns.get("employee_code"));
            String email = csvValue(values, columns.get("email"));
            if (!code.isBlank()) requestedCodes.add(code.toUpperCase(Locale.ROOT));
            if (!email.isBlank()) requestedEmails.add(email.toLowerCase(Locale.ROOT));

            String role = csvValue(values, columns.get("role")).toUpperCase(Locale.ROOT);
            if ("MEMBER".equals(role)) {
                String teamCode = csvValue(values, columns.get("team_code"));
                if (!teamCode.isBlank()) requestedTeamCodes.add(teamCode.toUpperCase(Locale.ROOT));
            } else if ("TEAM_LEAD".equals(role)) {
                String teamCodes = csvValue(values, columns.get("team_lead_team_codes"));
                for (String teamCode : teamCodes.split("[|;]")) {
                    if (!teamCode.isBlank()) requestedTeamCodes.add(teamCode.trim().toUpperCase(Locale.ROOT));
                }
            }
        }

        Set<String> existingCodes = requestedCodes.isEmpty() ? Set.of()
                : new HashSet<>(employees.findExistingEmployeeCodes(requestedCodes));
        Set<String> existingEmails = requestedEmails.isEmpty() ? Set.of()
                : new HashSet<>(employees.findExistingEmployeeEmails(requestedEmails));
        Map<String, Team> teamsByCode = new HashMap<>();
        if (!requestedTeamCodes.isEmpty()) {
            teams.findByNormalizedCodeIn(requestedTeamCodes).forEach(team ->
                    teamsByCode.put(team.getCode().toUpperCase(Locale.ROOT), team));
        }

        Set<String> seenCodes = new HashSet<>();
        Set<String> seenEmails = new HashSet<>();
        List<EmployeeBulkImportRow> rows = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            int rowNumber = i + 1;
            List<String> values = csvRows.get(i - 1);
            String code = csvValue(values, columns.get("employee_code"));
            String firstName = csvValue(values, columns.get("first_name"));
            String lastName = csvValue(values, columns.get("last_name"));
            String email = csvValue(values, columns.get("email"));
            String role = csvValue(values, columns.get("role")).toUpperCase(Locale.ROOT);
            String teamCode = csvValue(values, columns.get("team_code"));
            String leadTeamCodes = csvValue(values, columns.get("team_lead_team_codes"));
            String startRaw = csvValue(values, columns.get("employment_start_date"));
            String endRaw = csvValue(values, columns.get("employment_end_date"));
            String status = csvValue(values, columns.get("status"));
            if (status.isBlank()) status = "ACTIVE";
            String rotationEligibleRaw = csvValue(values, columns.get("rotation_eligible"));
            String rotationStartRaw = csvValue(values, columns.get("rotation_start_date"));
            String rotationEndRaw = csvValue(values, columns.get("rotation_end_date"));
            String membershipStartRaw = csvValue(values, columns.get("team_membership_start_date"));
            String membershipEndRaw = csvValue(values, columns.get("team_membership_end_date"));

            List<String> errors = new ArrayList<>();
            if (code.isBlank() || code.length() > 40) errors.add("employee_code is required (max 40)");
            if (firstName.isBlank() || firstName.length() > 100) errors.add("first_name is required (max 100)");
            if (lastName.isBlank() || lastName.length() > 100) errors.add("last_name is required (max 100)");
            if (email.isBlank() || email.length() > 254) errors.add("email is required (max 254)");
            if (!Set.of("ADMIN", "MANAGER", "TEAM_LEAD", "MEMBER").contains(role)) {
                errors.add("role must be ADMIN, MANAGER, TEAM_LEAD, or MEMBER");
            }
            if (!Set.of("ACTIVE", "INACTIVE").contains(status.toUpperCase(Locale.ROOT))) {
                errors.add("status must be ACTIVE or INACTIVE");
            }
            String normalizedStatus = status.toUpperCase(Locale.ROOT);

            LocalDate start = null;
            if (!startRaw.isBlank()) {
                try { start = LocalDate.parse(startRaw); }
                catch (DateTimeParseException exception) { errors.add("employment_start_date must be YYYY-MM-DD"); }
            }
            LocalDate end = null;
            if (!endRaw.isBlank()) {
                try { end = LocalDate.parse(endRaw); }
                catch (DateTimeParseException exception) { errors.add("employment_end_date must be YYYY-MM-DD"); }
            }
            if (start != null && end != null && end.isBefore(start)) {
                errors.add("employment_end_date must not precede employment_start_date");
            }

            boolean excludedRole = "ADMIN".equals(role) || "MANAGER".equals(role);
            boolean rotationEligible;
            if (rotationEligibleRaw.isBlank()) {
                rotationEligible = "ACTIVE".equals(normalizedStatus) && !excludedRole;
            } else {
                String normRot = rotationEligibleRaw.trim().toLowerCase(Locale.ROOT);
                if (Set.of("true", "yes", "1", "y").contains(normRot)) {
                    rotationEligible = true;
                } else if (Set.of("false", "no", "0", "n").contains(normRot)) {
                    rotationEligible = false;
                } else {
                    rotationEligible = false;
                    errors.add("rotation_eligible must be true or false");
                }
            }
            if (rotationEligible && excludedRole) {
                errors.add(role + " role cannot be rotation_eligible=true");
                rotationEligible = false;
            }
            if (rotationEligible && "INACTIVE".equals(normalizedStatus)) {
                errors.add("INACTIVE employees cannot be rotation_eligible=true");
                rotationEligible = false;
            }

            LocalDate rotationStart = null;
            if (!rotationStartRaw.isBlank()) {
                try { rotationStart = LocalDate.parse(rotationStartRaw); }
                catch (DateTimeParseException exception) { errors.add("rotation_start_date must be YYYY-MM-DD"); }
            } else if (rotationEligible) {
                rotationStart = start != null ? start : businessDates.today();
            }
            LocalDate rotationEnd = null;
            if (!rotationEndRaw.isBlank()) {
                try { rotationEnd = LocalDate.parse(rotationEndRaw); }
                catch (DateTimeParseException exception) { errors.add("rotation_end_date must be YYYY-MM-DD"); }
            } else if (rotationEligible) {
                rotationEnd = end;
            }
            if (rotationStart != null && rotationEnd != null && rotationEnd.isBefore(rotationStart)) {
                errors.add("rotation_end_date must not precede rotation_start_date");
            }

            LocalDate membershipStart = null;
            boolean explicitMembershipStart = !membershipStartRaw.isBlank();
            if (explicitMembershipStart) {
                try { membershipStart = LocalDate.parse(membershipStartRaw); }
                catch (DateTimeParseException exception) { errors.add("team_membership_start_date must be YYYY-MM-DD"); }
            } else {
                membershipStart = start != null ? start : businessDates.today();
            }
            LocalDate membershipEnd = null;
            if (!membershipEndRaw.isBlank()) {
                try { membershipEnd = LocalDate.parse(membershipEndRaw); }
                catch (DateTimeParseException exception) { errors.add("team_membership_end_date must be YYYY-MM-DD"); }
            } else {
                membershipEnd = end;
            }
            if (membershipStart != null && membershipEnd != null && membershipEnd.isBefore(membershipStart)) {
                errors.add("team_membership_end_date must not precede team_membership_start_date");
            }

            Long teamId = null;
            if ("MEMBER".equals(role)) {
                if (teamCode.isBlank()) errors.add("team_code is required for MEMBER");
                else {
                    Team team = teamsByCode.get(teamCode.toUpperCase(Locale.ROOT));
                    if (team == null || team.getStatus() != Team.Status.ACTIVE) {
                        errors.add("team_code references an unknown or inactive team");
                    } else {
                        teamId = team.getId();
                        if (team.getValidFrom() != null && membershipStart != null && membershipStart.isBefore(team.getValidFrom())) {
                            if (explicitMembershipStart) {
                                errors.add("team_membership_start_date (" + membershipStart + ") is before team "
                                        + team.getCode() + " effective start date (" + team.getValidFrom()
                                        + "). Leave blank to align automatically.");
                            } else {
                                membershipStart = team.getValidFrom();
                            }
                        }
                        if (team.getValidTo() != null && (membershipEnd == null || membershipEnd.isAfter(team.getValidTo()))) {
                            membershipEnd = team.getValidTo();
                        }
                    }
                }
            }
            List<Long> leadTeamIds = new ArrayList<>();
            if ("TEAM_LEAD".equals(role)) {
                if (leadTeamCodes.isBlank()) errors.add("team_lead_team_codes is required for TEAM_LEAD");
                else {
                    for (String leadCode : leadTeamCodes.split("[|;]")) {
                        Team team = teamsByCode.get(leadCode.trim().toUpperCase(Locale.ROOT));
                        if (team == null || team.getStatus() != Team.Status.ACTIVE) {
                            errors.add("Unknown or inactive Team Lead team: " + leadCode.trim());
                        } else {
                            leadTeamIds.add(team.getId());
                            if (team.getValidFrom() != null && membershipStart != null && membershipStart.isBefore(team.getValidFrom())) {
                                if (explicitMembershipStart) {
                                    errors.add("team_membership_start_date (" + membershipStart + ") is before team "
                                            + team.getCode() + " effective start date (" + team.getValidFrom()
                                            + "). Leave blank to align automatically.");
                                } else {
                                    membershipStart = team.getValidFrom();
                                }
                            }
                            if (team.getValidTo() != null && (membershipEnd == null || membershipEnd.isAfter(team.getValidTo()))) {
                                membershipEnd = team.getValidTo();
                            }
                        }
                    }
                }
            }

            if (!code.isBlank()) {
                if (!seenCodes.add(code.toUpperCase(Locale.ROOT))) errors.add("Duplicate employee_code in CSV");
            }
            if (!email.isBlank()) {
                if (!seenEmails.add(email.toLowerCase(Locale.ROOT))) errors.add("Duplicate email in CSV");
            }

            boolean assignable = errors.isEmpty() && "ACTIVE".equals(normalizedStatus) && rotationEligible && !excludedRole;
            String eligibilityReason;
            if (excludedRole) {
                eligibilityReason = "Excluded: " + role + " accounts cannot be assigned to holiday support rotation.";
            } else if (!"ACTIVE".equals(normalizedStatus)) {
                eligibilityReason = "Excluded: employment status is INACTIVE.";
            } else if (!rotationEligible) {
                eligibilityReason = "Excluded: rotation_eligible is false (manual/auto assignment disabled).";
            } else {
                eligibilityReason = "Eligible for manual & automatic assignment from " + rotationStart
                        + (rotationEnd != null ? " to " + rotationEnd : " (open-ended)") + ".";
            }

            if (!errors.isEmpty()) {
                rows.add(new EmployeeBulkImportRow(rowNumber, code, firstName, lastName, email,
                        role, teamId, leadTeamIds.stream().distinct().toList(), start, end,
                        normalizedStatus, "INVALID", String.join("; ", errors),
                        rotationEligible, rotationStart, rotationEnd, membershipStart, membershipEnd,
                        false, false, eligibilityReason));
            } else if (existingCodes.contains(code.toUpperCase(Locale.ROOT))
                    || existingEmails.contains(email.toLowerCase(Locale.ROOT))) {
                rows.add(new EmployeeBulkImportRow(rowNumber, code, firstName, lastName, email,
                        role, teamId, leadTeamIds.stream().distinct().toList(), start, end,
                        normalizedStatus, "DUPLICATE", "Employee code or email already exists.",
                        rotationEligible, rotationStart, rotationEnd, membershipStart, membershipEnd,
                        assignable, assignable, eligibilityReason));
            } else {
                rows.add(new EmployeeBulkImportRow(rowNumber, code, firstName, lastName, email,
                        role, teamId, leadTeamIds.stream().distinct().toList(), start, end,
                        normalizedStatus, "VALID", "Ready to import.",
                        rotationEligible, rotationStart, rotationEnd, membershipStart, membershipEnd,
                        assignable, assignable, eligibilityReason));
            }
        }
        return rows;
    }

    private static List<String> parseCsvLine(String line) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else quoted = !quoted;
            } else if (ch == ',' && !quoted) {
                result.add(current.toString().trim());
                current.setLength(0);
            } else current.append(ch);
        }
        result.add(current.toString().trim());
        return result;
    }

    private static String csvValue(List<String> values, Integer index) {
        if (index == null || index >= values.size()) return "";
        return values.get(index) == null ? "" : values.get(index).trim();
    }

    public record EmployeeBulkImportPreview(int totalRows, int validCount, int duplicateCount,
                                            int invalidCount, List<EmployeeBulkImportRow> rows) {}
    public record EmployeeBulkImportRow(int rowNumber, String employeeCode, String firstName,
            String lastName, String email, String roleCode, Long teamId, List<Long> teamLeadTeamIds,
            LocalDate employmentStartDate, LocalDate employmentEndDate, String employmentStatus,
            String validationStatus, String message,
            boolean rotationEligible, LocalDate rotationStartDate, LocalDate rotationEndDate,
            LocalDate teamMembershipStartDate, LocalDate teamMembershipEndDate,
            boolean manualAssignmentEligible, boolean autoAssignmentEligible, String eligibilityReason) {
        public EmployeeBulkImportRow(int rowNumber, String employeeCode, String firstName,
                String lastName, String email, String roleCode, Long teamId, List<Long> teamLeadTeamIds,
                LocalDate employmentStartDate, LocalDate employmentEndDate, String employmentStatus,
                String validationStatus, String message) {
            this(rowNumber, employeeCode, firstName, lastName, email, roleCode, teamId, teamLeadTeamIds,
                    employmentStartDate, employmentEndDate, employmentStatus, validationStatus, message,
                    false, null, null, employmentStartDate, employmentEndDate, false, false, "");
        }
    }
    public record EmployeeBulkImportResult(int createdCount, int skippedCount, int failedCount,
                                           List<EmployeeBulkImportError> errors) {}
    public record EmployeeBulkImportError(int rowNumber, String employeeCode, String message) {}
    @Transactional
    public Employee createEmployee(String code, String firstName, String lastName, String email,
            LocalDate employmentStart, LocalDate employmentEnd, LocalDate eligibleFrom,
            LocalDate eligibleTo, String roleCode, Long teamId, List<Long> teamLeadTeamIds,
            Authentication caller) {
        return createEmployeeWithMembershipDates(code, firstName, lastName, email,
                employmentStart, employmentEnd, eligibleFrom, eligibleTo, roleCode, teamId,
                teamLeadTeamIds, null, null, caller);
    }

    @Transactional
    public Employee createEmployeeWithMembershipDates(String code, String firstName, String lastName, String email,
            LocalDate employmentStart, LocalDate employmentEnd, LocalDate eligibleFrom,
            LocalDate eligibleTo, String roleCode, Long teamId, List<Long> teamLeadTeamIds,
            LocalDate membershipStartOverride, LocalDate membershipEndOverride,
            Authentication caller) {
        String resolvedRole = (roleCode == null || roleCode.isBlank())
                ? "MEMBER" : roleCode.trim().toUpperCase(java.util.Locale.ROOT);
        if ("MEMBER".equals(resolvedRole) && teamId == null) {
            throw validation("Team Member employees must be assigned to a team.");
        }
        if ("TEAM_LEAD".equals(resolvedRole)
                && (teamLeadTeamIds == null || teamLeadTeamIds.isEmpty())) {
            throw validation("Team Lead employees must be assigned to at least one team.");
        }
        if (!"MEMBER".equals(resolvedRole) && !"TEAM_LEAD".equals(resolvedRole)
                && (teamId != null || (teamLeadTeamIds != null && !teamLeadTeamIds.isEmpty()))) {
            throw validation("Team assignments are only valid for Team Member and Team Lead roles.");
        }

        Employee saved = createEmployee(code, firstName, lastName, email, employmentStart,
                employmentEnd, eligibleFrom, eligibleTo, resolvedRole, caller);
        LocalDate assignmentStart = membershipStartOverride != null
                ? membershipStartOverride
                : (employmentStart != null ? employmentStart : businessDates.today());
        LocalDate assignmentEnd = membershipEndOverride != null ? membershipEndOverride : employmentEnd;
        if ("MEMBER".equals(resolvedRole)) {
            addMembership(saved.getId(), teamId, assignmentStart, assignmentEnd, caller);
        } else if ("TEAM_LEAD".equals(resolvedRole)) {
            for (Long leadTeamId : teamLeadTeamIds.stream().distinct().toList()) {
                addMembership(saved.getId(), leadTeamId, assignmentStart, assignmentEnd, caller);
                Team leadTeam = teams.findById(leadTeamId)
                        .orElseThrow(() -> notFound("Team not found."));
                appointTeamLead(leadTeamId, "\"" + leadTeam.getRowVersion() + "\"",
                        saved.getId(), assignmentStart, caller);
            }
        }
        return saved;
    }

    /** @deprecated Legacy v1 compatibility method using {@code displayName}; prefer {@link #createEmployee}. */
    @Deprecated(since = "v2", forRemoval = false)
    @Transactional
    public Employee createLegacyEmployee(String code, String displayName, String email,
            LocalDate employmentStart, LocalDate employmentEnd, boolean rotationEligible,
            Authentication caller) {
        String[] parts = legacyNameParts(displayName);
        LocalDate eligibleFrom = rotationEligible && employmentStart != null ? employmentStart : null;
        LocalDate eligibleTo = rotationEligible ? employmentEnd : null;
        Employee employee = createEmployee(code, parts[0], parts[1], email, employmentStart,
                employmentEnd, eligibleFrom, eligibleTo, caller);
        employee.preserveLegacyDisplayName(displayName);
        return employees.save(employee);
    }

    /** @deprecated Legacy v1 compatibility method using {@code displayName}; prefer {@link #updateEmployee}. */
    @Deprecated(since = "v2", forRemoval = false)
    @Transactional
    public Employee updateLegacyEmployee(Long employeeId, String ifMatch, String code,
            String displayName, String email, LocalDate employmentStart, LocalDate employmentEnd,
            boolean rotationEligible, Authentication caller) {
        String[] parts = legacyNameParts(displayName);
        Employee employee = updateEmployee(employeeId, ifMatch, code, parts[0], parts[1], email,
                employmentStart, employmentEnd,
                rotationEligible && employmentStart != null ? employmentStart : null,
                rotationEligible ? employmentEnd : null, caller);
        employee.preserveLegacyDisplayName(displayName);
        return employees.save(employee);
    }

    private static String[] legacyNameParts(String displayName) {
        if (displayName == null || displayName.isBlank() || displayName.trim().length() > 160) {
            throw validation("displayName is required and must be at most 160 characters.");
        }
        String normalized = displayName.trim().replaceAll("\\s+", " ");
        int separator = normalized.indexOf(' ');
        if (separator < 0) return new String[]{normalized, normalized};
        return new String[]{normalized.substring(0, separator),
                normalized.substring(separator + 1)};
    }

    @Transactional(readOnly = true)
    public Employee getEmployee(Long employeeId, Authentication caller) {
        requireEmployeeScope(employeeId, caller, false);
        return employees.findById(employeeId).orElseThrow(() -> notFound("Employee not found."));
    }

    @Transactional
    public Employee updateEmployee(Long employeeId, String ifMatch, String code, String firstName,
            String lastName, String email, LocalDate employmentStart, LocalDate employmentEnd,
            LocalDate eligibleFrom, LocalDate eligibleTo, Authentication caller) {
        requireOrg(caller, "ORG.USER.MANAGE", true);
        Employee employee = employees.findByIdForUpdate(employeeId)
                .orElseThrow(() -> notFound("Employee not found."));
        requireVersion(ifMatch, employee.getRowVersion());
        if (!employee.getEmployeeCode().equalsIgnoreCase(code.trim())
                && employees.existsByEmployeeCodeIgnoreCase(code.trim())) throw conflict("Employee code already exists.");
        if (!employee.getWorkEmail().equalsIgnoreCase(email.trim())
                && employees.existsByWorkEmailIgnoreCase(email.trim())) throw conflict("Work email already exists.");
        String before = employeeReference(employee);
        try {
            employee.updateProfile(code, firstName, lastName, email, employmentStart, employmentEnd,
                    eligibleFrom, eligibleTo, now());
        } catch (IllegalArgumentException exception) {
            throw validation(exception.getMessage());
        }
        UserAccount account = accounts.findByEmployeeId(employeeId).orElse(null);
        if (account != null && !account.getEmail().equalsIgnoreCase(email.trim())) {
            Number duplicateEmail = (Number) entityManager.createNativeQuery("""
                    select count(*) from user_account
                    where lower(email) = lower(:email) and id <> :accountId
                    """).setParameter("email", email.trim())
                    .setParameter("accountId", account.getId()).getSingleResult();
            if (duplicateEmail.intValue() > 0) throw conflict("Work email is already used by another account.");
            account.updateEmail(email, now());
            accounts.save(account);
            if (sessionRevoker != null) sessionRevoker.revoke(account.getUsername());
        }
        entityManager.flush();
        audit("EMPLOYEE_UPDATED", "EMPLOYEE", employeeId, before, employeeReference(employee), caller);
        return employee;
    }

    @Transactional
    public Employee setEmployeeActive(Long employeeId, String ifMatch, boolean active,
            Authentication caller) {
        requireOrg(caller, "ORG.USER.MANAGE", true);
        Employee employee = employees.findByIdForUpdate(employeeId)
                .orElseThrow(() -> notFound("Employee not found."));
        requireVersion(ifMatch, employee.getRowVersion());
        Employee.Status next = active ? Employee.Status.ACTIVE : Employee.Status.INACTIVE;
        if (employee.getStatus() == next) return employee;
        String before = "status=" + employee.getStatus();
        employee.setActive(active, now());
        UserAccount account = accounts.findByEmployeeId(employeeId).orElse(null);
        if (!active && account != null && sessionRevoker != null) {
            sessionRevoker.revoke(account.getUsername());
        }
        entityManager.flush();
        audit(active ? "EMPLOYEE_ACTIVATED" : "EMPLOYEE_DEACTIVATED",
                "EMPLOYEE", employeeId, before, "status=" + next, caller);
        return employee;
    }

    @Transactional(readOnly = true)
    public Page<RoleView> listRoles(int page, int size, Authentication caller) {
        requirePermission(caller, "ORG.USER.READ");
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery("""
                select r.id, r.role_code, r.role_name,
                       group_concat(distinct p.permission_code order by p.permission_code separator ',')
                from app_role r
                left join role_permission rp on rp.role_id = r.id
                left join permission p on p.id = rp.permission_id
                group by r.id, r.role_code, r.role_name
                order by r.role_code
                """).getResultList();
        List<RoleView> roles = rows.stream().map(row -> new RoleView(
                ((Number) row[0]).longValue(), (String) row[1], (String) row[2],
                row[3] == null ? List.<String>of()
                        : List.of(((String) row[3]).split(","))))
                .toList();
        return sliceRoles(roles, page, size);
    }

    @Transactional(readOnly = true)
    public Page<RoleAssignmentView> listRoleAssignments(Long employeeId, int page, int size,
            Authentication caller) {
        requireEmployeeScope(employeeId, caller, false);
        UserAccount account = accounts.findByEmployeeId(employeeId)
                .orElseThrow(() -> notFound("Account not found."));
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery("""
                select ura.id, ura.role_id, r.role_code, ura.valid_from, ura.valid_to
                from user_role_assignment ura
                join app_role r on r.id = ura.role_id
                where ura.user_account_id = :accountId
                order by ura.valid_from desc, ura.id desc
                """).setParameter("accountId", account.getId()).getResultList();
        List<RoleAssignmentView> assignments = rows.stream().map(row ->
                new RoleAssignmentView(((Number) row[0]).longValue(),
                        ((Number) row[1]).longValue(), (String) row[2], employeeId,
                        ((java.sql.Date) row[3]).toLocalDate(),
                        row[4] == null ? null : ((java.sql.Date) row[4]).toLocalDate()))
                .toList();
        return sliceRoleAssignments(assignments, page, size);
    }

    @Transactional
    public RoleAssignmentView createRoleAssignment(Long employeeId, Long roleId,
            LocalDate effectiveFrom, LocalDate effectiveTo, Authentication caller) {
        requireOrg(caller, "ORG.ROLE.MANAGE", true);
        if (effectiveFrom == null) throw validation("effectiveFrom is required.");
        if (effectiveTo != null && effectiveTo.isBefore(effectiveFrom)) {
            throw validation("effectiveTo must not precede effectiveFrom.");
        }
        Employee employee = employees.findById(employeeId)
                .orElseThrow(() -> notFound("Employee not found."));
        if (employee.getEmploymentStartDate() != null
                && effectiveFrom.isBefore(employee.getEmploymentStartDate())
                || (employee.getEmploymentEndDate() != null
                && (effectiveTo == null || effectiveTo.isAfter(employee.getEmploymentEndDate())))) {
            throw validation("Role assignment dates must remain within the employee's employment interval.");
        }
        UserAccount account = accounts.findByEmployeeId(employeeId)
                .orElseThrow(() -> notFound("Account not found."));
        entityManager.createNativeQuery("select id from user_account where id = :accountId for update")
                .setParameter("accountId", account.getId()).getSingleResult();
        @SuppressWarnings("unchecked")
        List<Object[]> roleRows = entityManager.createNativeQuery("""
                select id, role_code from app_role where id = :roleId
                """).setParameter("roleId", roleId).getResultList();
        if (roleRows.isEmpty()) throw notFound("Role not found.");
        Object[] roleRow = roleRows.getFirst();
        Number sameRoleOverlapping = (Number) entityManager.createNativeQuery("""
                select count(*) from user_role_assignment
                where user_account_id = :accountId and role_id = :roleId
                and (:effectiveTo is null or valid_from <= :effectiveTo)
                and (valid_to is null or valid_to >= :effectiveFrom)
                """).setParameter("accountId", account.getId())
                .setParameter("roleId", roleId)
                .setParameter("effectiveTo", effectiveTo)
                .setParameter("effectiveFrom", effectiveFrom)
                .getSingleResult();
        if (sameRoleOverlapping != null && sameRoleOverlapping.intValue() > 0) {
            throw validation("Role assignment overlaps an existing assignment.");
        }
        // Enforce strictly one primary role per account: close or replace any other overlapping role assignment.
        entityManager.createNativeQuery("""
                update user_role_assignment
                set valid_to = :priorEnd
                where user_account_id = :accountId
                  and role_id <> :roleId
                  and valid_from < :effectiveFrom
                  and (valid_to is null or valid_to >= :effectiveFrom)
                """).setParameter("priorEnd", effectiveFrom.minusDays(1))
                .setParameter("accountId", account.getId())
                .setParameter("roleId", roleId)
                .setParameter("effectiveFrom", effectiveFrom)
                .executeUpdate();
        entityManager.createNativeQuery("""
                delete from user_role_assignment
                where user_account_id = :accountId
                  and role_id <> :roleId
                  and valid_from >= :effectiveFrom
                  and (:effectiveTo is null or valid_from <= :effectiveTo)
                """).setParameter("accountId", account.getId())
                .setParameter("roleId", roleId)
                .setParameter("effectiveFrom", effectiveFrom)
                .setParameter("effectiveTo", effectiveTo)
                .executeUpdate();
        Long actorId = actorId(caller);
        entityManager.createNativeQuery("""
                insert into user_role_assignment
                    (user_account_id, role_id, valid_from, valid_to,
                     assigned_by_user_account_id, reason, created_at_utc)
                values (:accountId, :roleId, :effectiveFrom, :effectiveTo, :actorId,
                        'Role assigned through employee administration', :now)
                """).setParameter("accountId", account.getId())
                .setParameter("roleId", roleId)
                .setParameter("effectiveFrom", effectiveFrom)
                .setParameter("effectiveTo", effectiveTo)
                .setParameter("actorId", actorId)
                .setParameter("now", LocalDateTime.ofInstant(now(), ZoneOffset.UTC))
                .executeUpdate();
        Number id = (Number) entityManager.createNativeQuery("select last_insert_id()").getSingleResult();
        if (sessionRevoker != null) sessionRevoker.revoke(account.getUsername());
        audit("ROLE_ASSIGNED", "ROLE_ASSIGNMENT", id.longValue(), null,
                "employeeId=" + employee.getId() + ";roleId=" + roleId, caller);
        return new RoleAssignmentView(id.longValue(), roleId, (String) roleRow[1], employeeId,
                effectiveFrom, effectiveTo);
    }

    private Page<RoleView> sliceRoles(List<RoleView> values, int page, int size) {
        int start = Math.min(page * size, values.size());
        int end = Math.min(start + size, values.size());
        return new PageImpl<>(values.subList(start, end),
                PageRequest.of(page, size), values.size());
    }

    private Page<RoleAssignmentView> sliceRoleAssignments(List<RoleAssignmentView> values,
            int page, int size) {
        int start = Math.min(page * size, values.size());
        int end = Math.min(start + size, values.size());
        return new PageImpl<>(values.subList(start, end),
                PageRequest.of(page, size), values.size());
    }

    public record RoleView(Long id, String code, String name, List<String> permissions) { }
    public record RoleAssignmentView(Long id, Long roleId, String roleCode, Long employeeId,
            LocalDate effectiveFrom, LocalDate effectiveTo) { }

    @Transactional(readOnly = true)
    public Page<Team> listTeams(int page, int size, Authentication caller) {
        if (authorization.isOrganizationScoped(caller)) return teams.findAll(PageRequest.of(page, size));
        Set<Long> ids = authorization.teamScopes(caller);
        if (ids.isEmpty()) throw new AccessDeniedException("No team scope is granted.");
        return teams.findByIdIn(ids, PageRequest.of(page, size));
    }

    @Transactional
    public Team createTeam(String code, String name, Authentication caller) {
        requireOrg(caller, "ORG.TEAM.MANAGE", true);
        if (teams.existsByCodeIgnoreCase(code.trim())) throw conflict("Team code already exists.");
        Team saved = teams.save(new Team(code, name, businessDates.today(), now()));
        audit("TEAM_CREATED", "TEAM", saved.getId(), null,
                "code=" + saved.getCode() + ";name=" + saved.getName(), caller);
        return saved;
    }

    @Transactional
    public Team updateTeam(Long teamId, String ifMatch, String code, String name,
            boolean active, LocalDate effectiveTo, Authentication caller) {
        requireOrg(caller, "ORG.TEAM.MANAGE", true);
        Team team = lockTeam(teamId);
        requireVersion(ifMatch, team.getRowVersion());
        if (!team.getCode().equalsIgnoreCase(code.trim())
                && teams.existsByCodeIgnoreCaseAndIdNot(code.trim(), teamId)) {
            throw conflict("Team code already exists.");
        }
        String before = "code=" + team.getCode() + ";name=" + team.getName()
                + ";status=" + team.getStatus() + ";validTo=" + team.getValidTo();
        if (active && team.getStatus() != Team.Status.ACTIVE) {
            throw new InvalidOrganizationState("A deactivated team cannot be reactivated; create a new team.");
        }
        try {
            team.updateProfile(code, name, now());
            if (!active) {
                if (effectiveTo == null) throw validation("effectiveTo is required when deactivating a team.");
                LocalDate today = businessDates.today();
                boolean leadContinues = teamLeads.findTeamHistoryForUpdate(teamId).stream()
                        .anyMatch(lead -> lead.getValidTo() == null || lead.getValidTo().isAfter(effectiveTo));
                boolean membershipContinues = memberships.findByTeamIdOrderByValidFromDesc(teamId).stream()
                        .filter(m -> m.getStatus() == TeamMembership.Status.ACTIVE)
                        .anyMatch(m -> m.getValidTo() == null || m.getValidTo().isAfter(effectiveTo));
                if (effectiveTo.isBefore(today) || leadContinues || membershipContinues) {
                    throw new InvalidOrganizationState(
                            "End active Team Lead assignments and memberships on or before the team end date first; historical intervals are preserved.");
                }
                team.deactivate(effectiveTo, now());
            }
        } catch (IllegalArgumentException exception) {
            throw validation(exception.getMessage());
        }
        entityManager.flush();
        audit(active ? "TEAM_UPDATED" : "TEAM_DEACTIVATED", "TEAM", teamId, before,
                "code=" + team.getCode() + ";name=" + team.getName()
                        + ";status=" + team.getStatus() + ";validTo=" + team.getValidTo(), caller);
        return team;
    }

    @Transactional(readOnly = true)
    public List<TeamMembership> memberships(Long employeeId, Authentication caller) {
        requireEmployeeScope(employeeId, caller, true);
        employees.findById(employeeId).orElseThrow(() -> notFound("Employee not found."));
        return memberships.findByEmployeeIdOrderByValidFromDesc(employeeId);
    }

    @Transactional
    public TeamMembership addMembership(Long employeeId, Long teamId, LocalDate from, LocalDate to,
            Authentication caller) {
        requireOrg(caller, "ORG.MEMBERSHIP.MANAGE", true);
        Team team = teams.findById(teamId).orElseThrow(() -> notFound("Team not found."));
        if (team.getStatus() != Team.Status.ACTIVE || from == null || from.isBefore(team.getValidFrom())
                || (team.getValidTo() != null && (to == null || to.isAfter(team.getValidTo())))) {
            throw validation("Membership dates must be within an active team's effective interval.");
        }
        Employee employee = employees.findByIdForUpdate(employeeId)
                .orElseThrow(() -> notFound("Employee not found."));
        if (employee.getStatus() != Employee.Status.ACTIVE) {
            throw validation("Inactive employees cannot receive new team memberships.");
        }
        List<TeamMembership> history = memberships.findEmployeeHistoryForUpdate(employeeId);
        try {
            MembershipPolicy.requireNoOverlap(history, from, to);
            TeamMembership saved = memberships.save(new TeamMembership(employeeId, teamId, from, to, now()));
            audit("TEAM_MEMBERSHIP_CREATED", "TEAM_MEMBERSHIP", saved.getId(), null,
                    "employeeId=" + employee.getId() + ";teamId=" + teamId + ";from=" + from + ";to=" + to,
                    caller);
            return saved;
        } catch (IllegalArgumentException exception) {
            throw validation(exception.getMessage());
        }
    }

    @Transactional
    public TeamMembership correctFutureMembership(Long employeeId, Long membershipId, String ifMatch,
            LocalDate from, LocalDate to, String reason, Authentication caller) {
        requireOrg(caller, "ORG.MEMBERSHIP.MANAGE", true);
        if (reason == null || reason.isBlank() || reason.trim().length() > 500) {
            throw validation("A correction reason of at most 500 characters is required.");
        }
        Employee employee = employees.findByIdForUpdate(employeeId)
                .orElseThrow(() -> notFound("Employee not found."));
        TeamMembership membership = memberships.findByIdForUpdate(membershipId)
                .filter(row -> row.getEmployeeId().equals(employeeId))
                .orElseThrow(() -> notFound("Team membership not found."));
        requireVersion(ifMatch, membership.getRowVersion());
        Team team = teams.findById(membership.getTeamId()).orElseThrow(() -> notFound("Team not found."));
        if (team.getStatus() != Team.Status.ACTIVE || from == null || from.isBefore(team.getValidFrom())
                || (team.getValidTo() != null && (to == null || to.isAfter(team.getValidTo())))) {
            throw validation("Corrected membership dates must be within an active team's effective interval.");
        }
        List<TeamMembership> history = memberships.findEmployeeHistoryForUpdate(employeeId);
        List<TeamMembership> otherIntervals = history.stream()
                .filter(row -> !row.getId().equals(membershipId)).toList();
        try {
            MembershipPolicy.requireNoOverlap(otherIntervals, from, to);
            String before = "from=" + membership.getValidFrom() + ";to=" + membership.getValidTo();
            membership.correctFutureInterval(from, to, businessDates.today(), now());
            entityManager.flush();
            audit("TEAM_MEMBERSHIP_CORRECTED", "TEAM_MEMBERSHIP", membershipId, before,
                    truncate("from=" + from + ";to=" + to + ";reason=" + reason.trim(), 255), caller);
            return membership;
        } catch (IllegalArgumentException exception) {
            throw validation(exception.getMessage());
        }
    }

    @Transactional
    public TeamMembership endMembership(Long employeeId, Long membershipId, String ifMatch,
            LocalDate effectiveTo, String reason, Authentication caller) {
        requireOrg(caller, "ORG.MEMBERSHIP.MANAGE", true);
        if (reason == null || reason.isBlank() || reason.trim().length() > 500) {
            throw validation("A reason of at most 500 characters is required.");
        }
        employees.findByIdForUpdate(employeeId).orElseThrow(() -> notFound("Employee not found."));
        TeamMembership membership = memberships.findByIdForUpdate(membershipId)
                .filter(row -> row.getEmployeeId().equals(employeeId))
                .orElseThrow(() -> notFound("Team membership not found."));
        requireVersion(ifMatch, membership.getRowVersion());
        Team team = teams.findById(membership.getTeamId()).orElseThrow(() -> notFound("Team not found."));
        if (team.getValidTo() != null && (effectiveTo == null || effectiveTo.isAfter(team.getValidTo()))) {
            throw validation("Membership cannot extend beyond the team's effective end date.");
        }
        String before = "from=" + membership.getValidFrom() + ";to=" + membership.getValidTo();
        try {
            membership.endOn(effectiveTo, businessDates.today(), now());
        } catch (IllegalArgumentException exception) {
            throw validation(exception.getMessage());
        }
        entityManager.flush();
        audit("TEAM_MEMBERSHIP_ENDED", "TEAM_MEMBERSHIP", membershipId, before,
                truncate("from=" + membership.getValidFrom() + ";to=" + effectiveTo + ";reason=" + reason.trim(), 255),
                caller);
        return membership;
    }

    @Transactional(readOnly = true)
    public TeamLeadHistory teamLeadHistory(Long teamId, int page, int size, Authentication caller) {
        Team team = teams.findById(teamId).orElseThrow(() -> notFound("Team not found."));
        requirePermission(caller, "ORG.USER.READ");
        List<TeamLeadAssignment> rows = teamLeads.findByTeamIdOrderByValidFromDesc(teamId);
        if (!authorization.isOrganizationScoped(caller)) {
            Long ownId = authorization.ownEmployeeId(caller);
            boolean teamScoped = authorization.teamScopes(caller).contains(teamId);
            rows = rows.stream().filter(row -> teamScoped || (ownId != null && ownId.equals(row.getEmployeeId()))).toList();
            if (!teamScoped && (ownId == null || rows.isEmpty())) throw notFound("Team Lead history not found.");
        }
        return new TeamLeadHistory(slice(rows, page, size), team.getRowVersion());
    }

    @Transactional
    public TeamLeadMutation appointTeamLead(Long teamId, String ifMatch, Long employeeId,
            LocalDate from, Authentication caller) {
        requireOrg(caller, "ORG.TEAM_LEAD.MANAGE", true);
        Team team = lockTeam(teamId);
        requireVersion(ifMatch, team.getRowVersion());
        List<TeamLeadAssignment> history = teamLeads.findTeamHistoryForUpdate(teamId);
        try {
            TeamLeadAssignmentPolicy.requireNoTeamOverlap(history, teamId, from, null);
            requireTeamLeadEligibility(employeeId, teamId, from, null);
        } catch (IllegalArgumentException exception) { throw validation(exception.getMessage()); }
        TeamLeadAssignment saved = teamLeads.save(new TeamLeadAssignment(teamId, employeeId, from, null,
                actorId(caller), now()));
        team.touch(now());
        entityManager.flush();
        audit("TEAM_LEAD_APPOINTED", "TEAM_LEAD_ASSIGNMENT", saved.getId(), null,
                assignmentReference(saved), caller);
        return new TeamLeadMutation(saved, team.getRowVersion());
    }

    @Transactional
    public TeamLeadMutation replaceTeamLead(Long teamId, Long assignmentId, String ifMatch,
            Long employeeId, LocalDate effectiveFrom, Authentication caller) {
        requireOrg(caller, "ORG.TEAM_LEAD.MANAGE", true);
        Team team = lockTeam(teamId);
        requireVersion(ifMatch, team.getRowVersion());
        List<TeamLeadAssignment> history = teamLeads.findTeamHistoryForUpdate(teamId);
        TeamLeadAssignment predecessor = history.stream().filter(a -> a.getId().equals(assignmentId))
                .findFirst().orElseThrow(() -> notFound("Team Lead assignment not found."));
        if (!effectiveFrom.isAfter(predecessor.getValidFrom())
                || (predecessor.getValidTo() != null && effectiveFrom.isAfter(predecessor.getValidTo()))) {
            throw validation("Replacement date must fall after the predecessor start and within its interval.");
        }
        String before = assignmentReference(predecessor);
        predecessor.closeOn(effectiveFrom.minusDays(1));
        try {
            TeamLeadAssignmentPolicy.requireNoTeamOverlap(history.stream().filter(a -> a != predecessor).toList(),
                    teamId, effectiveFrom, null);
            requireTeamLeadEligibility(employeeId, teamId, effectiveFrom, null);
        } catch (IllegalArgumentException exception) { throw validation(exception.getMessage()); }
        TeamLeadAssignment successor = teamLeads.save(new TeamLeadAssignment(teamId, employeeId, effectiveFrom,
                null, actorId(caller), now()));
        team.touch(now());
        entityManager.flush();
        audit("TEAM_LEAD_REPLACED", "TEAM_LEAD_ASSIGNMENT", successor.getId(), before,
                "predecessor=" + assignmentReference(predecessor) + ";successor=" + assignmentReference(successor), caller);
        return new TeamLeadMutation(successor, team.getRowVersion());
    }

    @Transactional
    public TeamLeadAssignment terminateTeamLead(Long teamId, Long assignmentId, String ifMatch,
            LocalDate effectiveTo, Authentication caller) {
        requireOrg(caller, "ORG.TEAM_LEAD.MANAGE", true);
        Team team = lockTeam(teamId);
        List<TeamLeadAssignment> history = teamLeads.findTeamHistoryForUpdate(teamId);
        TeamLeadAssignment assignment = history.stream().filter(a -> a.getId().equals(assignmentId))
                .findFirst().orElseThrow(() -> notFound("Team Lead assignment not found."));
        requireVersion(ifMatch, assignment.getRowVersion());
        String before = assignmentReference(assignment);
        try { assignment.closeOn(effectiveTo); }
        catch (IllegalArgumentException exception) { throw validation(exception.getMessage()); }
        team.touch(now());
        entityManager.flush();
        audit("TEAM_LEAD_TERMINATED", "TEAM_LEAD_ASSIGNMENT", assignmentId, before,
                assignmentReference(assignment), caller);
        return assignment;
    }

    @Transactional
    public TeamLeadAssignment correctTeamLead(Long teamId, Long assignmentId, String ifMatch,
            LocalDate from, LocalDate to, Authentication caller) {
        requireOrg(caller, "ORG.TEAM_LEAD.MANAGE", true);
        Team team = lockTeam(teamId);
        List<TeamLeadAssignment> history = teamLeads.findTeamHistoryForUpdate(teamId);
        TeamLeadAssignment assignment = history.stream().filter(a -> a.getId().equals(assignmentId))
                .findFirst().orElseThrow(() -> notFound("Team Lead assignment not found."));
        requireVersion(ifMatch, assignment.getRowVersion());
        if (assignment.getValidTo() == null || !assignment.getValidTo().isBefore(businessDates.today())) {
            throw validation("Only a closed historical Team Lead assignment can be corrected.");
        }
        String before = assignmentReference(assignment);
        try {
            TeamLeadAssignmentPolicy.requireNoTeamOverlap(history.stream().filter(a -> a != assignment).toList(),
                    teamId, from, to);
            assignment.correctPeriod(from, to);
        } catch (IllegalArgumentException exception) { throw validation(exception.getMessage()); }
        team.touch(now());
        entityManager.flush();
        audit("TEAM_LEAD_HISTORY_CORRECTED", "TEAM_LEAD_ASSIGNMENT", assignmentId, before,
                assignmentReference(assignment), caller);
        return assignment;
    }

    private void requireTeamLeadEligibility(Long employeeId, Long teamId, LocalDate from, LocalDate to) {
        Employee employee = employees.findByIdForUpdate(employeeId)
                .orElseThrow(() -> notFound("Employee not found."));
        Team team = teams.findById(teamId).orElseThrow(() -> notFound("Team not found."));
        if (employee.getStatus() != Employee.Status.ACTIVE) {
            throw validation("Inactive employees cannot be assigned as Team Leads.");
        }
        if (team.getStatus() != Team.Status.ACTIVE || from.isBefore(team.getValidFrom())
                || (team.getValidTo() != null
                && (to == null || to.isAfter(team.getValidTo())))) {
            throw validation("Team Lead assignment dates must remain within an active team's interval.");
        }
        List<TeamLeadAssignmentPolicy.EffectiveInterval> roleIntervals = teamLeads
                .findTeamLeadRoleIntervals(employeeId).stream()
                .map(i -> new TeamLeadAssignmentPolicy.EffectiveInterval(i.getValidFrom(), i.getValidTo())).toList();
        List<TeamLeadAssignmentPolicy.EffectiveInterval> membershipIntervals = memberships
                .findByEmployeeIdOrderByValidFromDesc(employeeId).stream()
                .filter(m -> m.getTeamId().equals(teamId))
                .map(m -> new TeamLeadAssignmentPolicy.EffectiveInterval(m.getValidFrom(), m.getValidTo())).toList();
        TeamLeadAssignmentPolicy.requireEligibleThroughout(roleIntervals, membershipIntervals, from, to);
    }

    private Team lockTeam(Long id) {
        return teams.findByIdForUpdate(id).orElseThrow(() -> notFound("Team not found."));
    }

    private void requireEmployeeScope(Long employeeId, Authentication caller, boolean includeHistory) {
        if (authorization.isOrganizationScoped(caller) || Objects.equals(authorization.ownEmployeeId(caller), employeeId)) return;
        Set<Long> teamIds = authorization.teamScopes(caller);
        if (teamIds.isEmpty()) throw notFound("Employee not found.");
        LocalDate today = businessDates.today();
        boolean visible = memberships.findByEmployeeIdOrderByValidFromDesc(employeeId).stream()
                .anyMatch(m -> teamIds.contains(m.getTeamId())
                        && (includeHistory || contains(m.getValidFrom(), m.getValidTo(), today)));
        if (!visible) throw notFound("Employee not found.");
    }

    private void requireOrg(Authentication caller, String permission, boolean admin) {
        if (!authorization.hasOrganizationPermission(caller, permission, admin)) {
            throw new AccessDeniedException("Organization permission and scope are required.");
        }
    }

    private void requirePermission(Authentication caller, String permission) {
        if (!authorization.hasPermission(caller, permission)) throw new AccessDeniedException("Permission is required.");
    }

    private Long actorId(Authentication caller) {
        return accounts.findByUsernameIgnoreCase(caller.getName()).map(a -> a.getId())
                .orElseThrow(() -> new AccessDeniedException("Authenticated account attribution is unavailable."));
    }

    private void audit(String action, String type, Long targetId, String before, String after,
            Authentication caller) {
        Long actor = actorId(caller);
        LocalDateTime timestamp = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        audit.append(actor, "USER", action, type, targetId, timestamp, null, null,
                truncate(before, 255), truncate(after, 255), "ORGANIZATION", timestamp);
    }

    private static String employeeReference(Employee employee) {
        return "employeeCode=" + employee.getEmployeeCode() + ";rowVersion=" + employee.getRowVersion();
    }
    private static String assignmentReference(TeamLeadAssignment assignment) {
        return "employeeId=" + assignment.getEmployeeId() + ";from=" + assignment.getValidFrom()
                + ";to=" + assignment.getValidTo() + ";rowVersion=" + assignment.getRowVersion();
    }
    private static String truncate(String value, int size) { return value == null || value.length() <= size ? value : value.substring(0, size); }
    public static String etag(long version) { return "\"" + version + "\""; }
    private void requireVersion(String supplied, long actual) {
        if (!etag(actual).equals(supplied)) throw conflict("If-Match version is stale.");
    }
    private Instant now() { return clock.instant(); }
    private static boolean contains(LocalDate from, LocalDate to, LocalDate date) {
        return !date.isBefore(from) && (to == null || !date.isAfter(to));
    }
    private static <T> Page<T> slice(List<T> values, int page, int size) {
        int start = (int) Math.min((long) page * size, values.size());
        int end = (int) Math.min((long) start + size, values.size());
        return new PageImpl<>(values.subList(start, end), PageRequest.of(page, size), values.size());
    }
    private static InvalidOrganizationState conflict(String message) { return new InvalidOrganizationState(message); }
    private static OrganizationValidationException validation(String message) { return new OrganizationValidationException(message); }
    private static OrganizationNotFound notFound(String message) { return new OrganizationNotFound(message); }

    public record TeamLeadHistory(Page<TeamLeadAssignment> page, long collectionVersion) { }
    public record TeamLeadMutation(TeamLeadAssignment assignment, long collectionVersion) { }
    public static class InvalidOrganizationState extends RuntimeException { public InvalidOrganizationState(String message) { super(message); } }
    public static class OrganizationValidationException extends RuntimeException { public OrganizationValidationException(String message) { super(message); } }
    public static class OrganizationNotFound extends RuntimeException { public OrganizationNotFound(String message) { super(message); } }
}
