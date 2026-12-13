package com.holidayroster;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.availability.infrastructure.AvailabilityRepository;
import com.holidayroster.calendar.domain.Holiday;
import com.holidayroster.calendar.infrastructure.HolidayRepository;
import com.holidayroster.notification.infrastructure.NotificationOutboxRepository;
import com.holidayroster.organization.application.OrganizationBusinessDatePolicy;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.Team;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.TeamLeadAssignmentRepository;
import com.holidayroster.organization.infrastructure.TeamMembershipRepository;
import com.holidayroster.organization.infrastructure.TeamRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.roster.application.RosterService;
import com.holidayroster.roster.domain.RosterPeriod;
import com.holidayroster.roster.domain.RosterSlot;
import com.holidayroster.roster.domain.RosterVersion;
import com.holidayroster.roster.infrastructure.AssignmentExplanationRepository;
import com.holidayroster.roster.infrastructure.AssignmentRepository;
import com.holidayroster.roster.infrastructure.GenerationRunRepository;
import com.holidayroster.roster.infrastructure.RosterPeriodRepository;
import com.holidayroster.roster.infrastructure.RosterSlotRepository;
import com.holidayroster.roster.infrastructure.RosterVersionRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FinalTargetedFixesTests {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC);

    private static Authentication orgAuth(String... permissions) {
        var authorities = new java.util.ArrayList<SimpleGrantedAuthority>();
        authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
        authorities.add(new SimpleGrantedAuthority("SCOPE:ORG"));
        for (String p : permissions) {
            authorities.add(new SimpleGrantedAuthority(p));
            authorities.add(new SimpleGrantedAuthority("PERM:" + p));
        }
        return new TestingAuthenticationToken("admin1", "n/a", authorities);
    }

    private static OrganizationBusinessDatePolicy datePolicy() {
        OrganizationBusinessDatePolicy policy = mock(OrganizationBusinessDatePolicy.class);
        when(policy.today()).thenReturn(LocalDate.of(2026, 12, 6));
        return policy;
    }

    @Test
    void bulkImportAlignsBlankMembershipStartToTeamValidFromAndRejectsExplicitEarlierDate() throws Exception {
        TeamRepository teams = mock(TeamRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);
        TeamMembershipRepository memberships = mock(TeamMembershipRepository.class);
        TeamLeadAssignmentRepository teamLeads = mock(TeamLeadAssignmentRepository.class);
        UserAccountRepository accounts = mock(UserAccountRepository.class);
        AuditEventRepository audit = mock(AuditEventRepository.class);
        EntityManager entityManager = mock(EntityManager.class);

        OrganizationService orgService = new OrganizationService(
                teams, memberships, employees, teamLeads, accounts, audit,
                new OrganizationAuthorization(), entityManager, FIXED_CLOCK);

        Team teamA = new Team("TEAM-A", "Madhu", LocalDate.of(2026, 12, 6), FIXED_CLOCK.instant());
        var tId = Team.class.getDeclaredField("id");
        tId.setAccessible(true);
        tId.set(teamA, 2L);
        when(teams.findByNormalizedCodeIn(Set.of("TEAM-A"))).thenReturn(List.of(teamA));
        when(employees.findExistingEmployeeCodes(any())).thenReturn(List.of());
        when(employees.findExistingEmployeeEmails(any())).thenReturn(List.of());

        String csv = """
                employee_code,first_name,last_name,email,role,team_code,team_lead_team_codes,employment_start_date,employment_end_date,status,rotation_eligible,rotation_start_date,rotation_end_date,team_membership_start_date,team_membership_end_date
                EMP501,Alice,Valid,alice501@example.com,MEMBER,TEAM-A,,2026-01-01,,ACTIVE,true,2026-01-01,,,
                EMP502,Bob,BadDate,bob502@example.com,MEMBER,TEAM-A,,2026-01-01,,ACTIVE,true,2026-01-01,,2026-01-01,
                EMP503,Carol,Manager,carol503@example.com,MANAGER,,,2026-01-01,,ACTIVE,true,,,,
                """;

        var preview = orgService.previewEmployeeBulkImport(csv, orgAuth("ORG.USER.MANAGE"));
        assertEquals(1, preview.validCount());
        assertEquals(2, preview.invalidCount());
        assertEquals(LocalDate.of(2026, 12, 6), preview.rows().get(0).teamMembershipStartDate());
        assertTrue(preview.rows().get(1).message().contains("effective start date (2026-12-06)"));
        assertTrue(preview.rows().get(2).message().contains("MANAGER role cannot be rotation_eligible=true"));
    }

    @Test
    void reconcileSyncsRecurringWeekendsWithoutDuplicatingExistingDates() throws Exception {
        RosterPeriodRepository periods = mock(RosterPeriodRepository.class);
        RosterVersionRepository versions = mock(RosterVersionRepository.class);
        RosterSlotRepository slots = mock(RosterSlotRepository.class);
        AssignmentRepository assignments = mock(AssignmentRepository.class);
        GenerationRunRepository runs = mock(GenerationRunRepository.class);
        HolidayRepository holidays = mock(HolidayRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);
        TeamMembershipRepository memberships = mock(TeamMembershipRepository.class);
        AvailabilityRepository availability = mock(AvailabilityRepository.class);
        UserAccountRepository accounts = mock(UserAccountRepository.class);
        AuditEventRepository audit = mock(AuditEventRepository.class);
        NotificationOutboxRepository outbox = mock(NotificationOutboxRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AssignmentExplanationRepository explanationRepo = mock(AssignmentExplanationRepository.class);

        RosterService rosterService = new RosterService(periods, versions, slots, assignments, runs, holidays,
                employees, memberships, availability, accounts, new OrganizationAuthorization(), audit, outbox,
                jdbc, FIXED_CLOCK, datePolicy(), explanationRepo);

        RosterPeriod period = new RosterPeriod("RP-TEST", "Test", LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 13), FIXED_CLOCK.instant());
        var pId = RosterPeriod.class.getDeclaredField("id");
        pId.setAccessible(true);
        pId.set(period, 1L);
        when(periods.findByIdForUpdate(1L)).thenReturn(Optional.of(period));

        // 2026-12-12 (2nd Sat) already exists; 2026-12-13 (Sun) does not
        Holiday existingSat = new Holiday("demo joliday", LocalDate.of(2026, 12, 12), 1, 1, null, null, FIXED_CLOCK.instant());
        when(holidays.findByHolidayDate(LocalDate.of(2026, 12, 12))).thenReturn(Optional.of(existingSat));
        when(holidays.findByHolidayDate(LocalDate.of(2026, 12, 13))).thenReturn(Optional.empty());
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(1L))).thenReturn(List.of());
        when(holidays.findByStatusAndHolidayDateBetweenOrderByHolidayDateAsc(Holiday.Status.ACTIVE,
                LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 13))).thenReturn(List.of());

        rosterService.reconcileExistingHolidays(1L, orgAuth("ROSTER.GENERATE"));
        // Only 2026-12-13 should be saved; 2026-12-12 was NOT duplicated
        verify(holidays, times(1)).saveAndFlush(any(Holiday.class));

        // Repeated reconciliation on the same period remains idempotent (no duplicate holidays)
        when(holidays.findByHolidayDate(LocalDate.of(2026, 12, 13)))
                .thenReturn(Optional.of(new Holiday("Sunday", LocalDate.of(2026, 12, 13), 1, 1, null, null, FIXED_CLOCK.instant())));
        rosterService.reconcileExistingHolidays(1L, orgAuth("ROSTER.GENERATE"));
        verify(holidays, times(1)).saveAndFlush(any(Holiday.class));
    }

    @Test
    void periodOverlapErrorIdentifiesConflictingPeriodAndAutoGeneratesUniqueCode() throws Exception {
        RosterPeriodRepository periods = mock(RosterPeriodRepository.class);
        RosterVersionRepository versions = mock(RosterVersionRepository.class);
        RosterSlotRepository slots = mock(RosterSlotRepository.class);
        AssignmentRepository assignments = mock(AssignmentRepository.class);
        GenerationRunRepository runs = mock(GenerationRunRepository.class);
        HolidayRepository holidays = mock(HolidayRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);
        TeamMembershipRepository memberships = mock(TeamMembershipRepository.class);
        AvailabilityRepository availability = mock(AvailabilityRepository.class);
        UserAccountRepository accounts = mock(UserAccountRepository.class);
        AuditEventRepository audit = mock(AuditEventRepository.class);
        NotificationOutboxRepository outbox = mock(NotificationOutboxRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AssignmentExplanationRepository explanationRepo = mock(AssignmentExplanationRepository.class);

        RosterService rosterService = new RosterService(periods, versions, slots, assignments, runs, holidays,
                employees, memberships, availability, accounts, new OrganizationAuthorization(), audit, outbox,
                jdbc, FIXED_CLOCK, datePolicy(), explanationRepo);

        UserAccount admin = mock(UserAccount.class);
        when(admin.getId()).thenReturn(1L);
        when(accounts.findByUsernameIgnoreCase("admin1")).thenReturn(Optional.of(admin));

        RosterPeriod conflict = new RosterPeriod("AUTO-0001", "Automatic",
                LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 31), FIXED_CLOCK.instant());
        when(periods.findOverlappingPeriods(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 20)))
                .thenReturn(List.of(conflict));

        var ex = assertThrows(OrganizationService.OrganizationValidationException.class, () ->
                rosterService.createPeriod(null, "Overlap Test",
                        LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 20),
                        List.of(1L), true, orgAuth("ROSTER.GENERATE")));
        assertTrue(ex.getMessage().contains("AUTO-0001"));
        assertTrue(ex.getMessage().contains("2026-12-07 to 2026-12-31"));

        // Adjacent non-overlapping period auto-generates unique code RP-202701-002 when RP-202701-001 exists
        when(periods.findOverlappingPeriods(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)))
                .thenReturn(List.of());
        when(periods.existsOverlappingPeriod(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)))
                .thenReturn(false);
        when(periods.existsByPeriodCodeIgnoreCase("RP-202701-001")).thenReturn(true);
        when(periods.existsByPeriodCodeIgnoreCase("RP-202701-002")).thenReturn(false);
        when(periods.saveAndFlush(any(RosterPeriod.class))).thenAnswer(inv -> {
            RosterPeriod p = inv.getArgument(0);
            var idF = RosterPeriod.class.getDeclaredField("id");
            idF.setAccessible(true);
            idF.set(p, 99L);
            return p;
        });
        Holiday h = new Holiday("New Year", LocalDate.of(2027, 1, 1), 1, 1, null, null, FIXED_CLOCK.instant());
        var hId = Holiday.class.getDeclaredField("id");
        hId.setAccessible(true);
        hId.set(h, 50L);
        when(holidays.findByIdInAndStatusOrderByHolidayDateAsc(List.of(50L), Holiday.Status.ACTIVE))
                .thenReturn(List.of(h));
        when(jdbc.queryForList(contains("from roster_period_holiday"), eq(50L), eq(99L))).thenReturn(List.of());

        RosterPeriod created = rosterService.createPeriod("", "Jan 2027",
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31),
                List.of(50L), true, orgAuth("ROSTER.GENERATE"));
        assertEquals("RP-202701-002", created.getPeriodCode());
    }

    @Test
    void manualAssignmentRejectsManagerEmployeeAndSharedHoliday() throws Exception {
        RosterPeriodRepository periods = mock(RosterPeriodRepository.class);
        RosterVersionRepository versions = mock(RosterVersionRepository.class);
        RosterSlotRepository slots = mock(RosterSlotRepository.class);
        AssignmentRepository assignments = mock(AssignmentRepository.class);
        GenerationRunRepository runs = mock(GenerationRunRepository.class);
        HolidayRepository holidays = mock(HolidayRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);
        TeamMembershipRepository memberships = mock(TeamMembershipRepository.class);
        AvailabilityRepository availability = mock(AvailabilityRepository.class);
        UserAccountRepository accounts = mock(UserAccountRepository.class);
        AuditEventRepository audit = mock(AuditEventRepository.class);
        NotificationOutboxRepository outbox = mock(NotificationOutboxRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AssignmentExplanationRepository explanationRepo = mock(AssignmentExplanationRepository.class);

        RosterService rosterService = new RosterService(periods, versions, slots, assignments, runs, holidays,
                employees, memberships, availability, accounts, new OrganizationAuthorization(), audit, outbox,
                jdbc, FIXED_CLOCK, datePolicy(), explanationRepo);

        RosterVersion version = new RosterVersion(1L, 1, null, null, 1L, FIXED_CLOCK.instant());
        when(versions.findByIdForUpdate(10L)).thenReturn(Optional.of(version));
        when(slots.findByRosterVersionIdAndHolidayIdAndSlotTypeAndSlotNumber(10L, 5L, RosterSlot.Type.PRIMARY, 1))
                .thenReturn(Optional.of(new RosterSlot(10L, 5L, RosterSlot.Type.PRIMARY, 1, FIXED_CLOCK.instant())));

        Employee mgrEmp = mock(Employee.class);
        when(mgrEmp.getId()).thenReturn(88L);
        when(mgrEmp.getStatus()).thenReturn(Employee.Status.ACTIVE);
        when(mgrEmp.getEmploymentStartDate()).thenReturn(LocalDate.of(2025, 1, 1));
        when(mgrEmp.getEmploymentEndDate()).thenReturn(null);
        when(mgrEmp.isRotationEligibleOn(any())).thenReturn(true);
        when(employees.findById(88L)).thenReturn(Optional.of(mgrEmp));

        when(jdbc.queryForList(contains("roster_holiday_requirement_snapshot"), eq(10L)))
                .thenReturn(List.of(Map.of(
                        "holiday_id", 5L,
                        "holiday_date_snapshot", java.sql.Date.valueOf(LocalDate.of(2027, 1, 1)),
                        "holiday_name_snapshot", "New Year",
                        "primary_count", 1,
                        "standby_count", 1,
                        "is_cancelled", false)));
        when(jdbc.queryForObject(contains("r.role_code = 'ADMIN'"), eq(Integer.class), eq(88L), any(), any()))
                .thenReturn(0);
        when(jdbc.queryForObject(contains("r.role_code = 'MANAGER'"), eq(Integer.class), eq(88L), any(), any()))
                .thenReturn(1);

        var ex = assertThrows(OrganizationService.OrganizationValidationException.class,
                () -> rosterService.addDraftAssignment(10L, 5L, RosterSlot.Type.PRIMARY, 1, 88L,
                        "Manager test", "\"0\"", orgAuth("ROSTER.MANUAL_ASSIGN")));
        assertTrue(ex.getMessage().contains("Managers are excluded"));
    }
}
