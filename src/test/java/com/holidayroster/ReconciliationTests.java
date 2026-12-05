package com.holidayroster;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.holidayroster.account.infrastructure.AccountAuthorityRepository;
import com.holidayroster.account.security.AccountUserDetailsService;
import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.authorization.infrastructure.ApprovalAuthorityGrantRepository;
import com.holidayroster.availability.infrastructure.AvailabilityRepository;
import com.holidayroster.calendar.application.CalendarService;
import com.holidayroster.calendar.domain.Holiday;
import com.holidayroster.calendar.infrastructure.HolidayRepository;
import com.holidayroster.notification.infrastructure.NotificationOutboxRepository;
import com.holidayroster.organization.application.OrganizationBusinessDatePolicy;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.TeamMembershipRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.replacement.infrastructure.AssignmentChangeRepository;
import com.holidayroster.replacement.infrastructure.ReplacementDecisionRepository;
import com.holidayroster.replacement.infrastructure.ReplacementRequestRepository;
import com.holidayroster.replacement.infrastructure.StandbyVacancyRepository;
import com.holidayroster.roster.application.RosterService;
import com.holidayroster.roster.domain.RosterPeriod;
import com.holidayroster.roster.domain.RosterSlot;
import com.holidayroster.roster.domain.RosterVersion;
import com.holidayroster.roster.infrastructure.AssignmentRepository;
import com.holidayroster.roster.infrastructure.GenerationRunRepository;
import com.holidayroster.roster.infrastructure.RosterPeriodRepository;
import com.holidayroster.roster.infrastructure.RosterSlotRepository;
import com.holidayroster.roster.infrastructure.RosterVersionRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

class ReconciliationTests {
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);

    private static OrganizationBusinessDatePolicy datePolicy() {
        OrganizationBusinessDatePolicy p = mock(OrganizationBusinessDatePolicy.class);
        when(p.today()).thenReturn(LocalDate.of(2026, 12, 1));
        return p;
    }

    private Authentication adminAuth() {
        return new TestingAuthenticationToken("admin", "pw",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"),
                        new SimpleGrantedAuthority("SCOPE:ORG"),
                        new SimpleGrantedAuthority("CALENDAR.READ"),
                        new SimpleGrantedAuthority("CALENDAR.MANAGE"),
                        new SimpleGrantedAuthority("ROSTER.READ"),
                        new SimpleGrantedAuthority("ROSTER.GENERATE"),
                        new SimpleGrantedAuthority("ROSTER.MANUAL_ASSIGN")));
    }

    @Test
    void holidayListUsesMysqlSafeBoundsWhenDatesAreOmitted() {
        HolidayRepository holidays = mock(HolidayRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);
        CalendarService service = new CalendarService(holidays, employees, new OrganizationAuthorization(), FIXED_CLOCK);
        when(holidays.findByHolidayDateBetweenOrderByHolidayDate(any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 25), 0));

        service.list(null, null, 0, 25, adminAuth());

        verify(holidays).findByHolidayDateBetweenOrderByHolidayDate(
                eq(LocalDate.of(1900, 1, 1)), eq(LocalDate.of(2100, 12, 31)), any());
    }

    @Test
    void holidayBulkImportPreviewAndCommitDetectDuplicatesAndSanitizeFormulaErrors() {
        HolidayRepository holidays = mock(HolidayRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);
        CalendarService service = new CalendarService(holidays, employees, new OrganizationAuthorization(), FIXED_CLOCK);
        when(employees.countActiveRotationEligibleOn(any())).thenReturn(10L);

        Holiday existing = new Holiday("Existing Day", LocalDate.of(2027, 1, 1), 1, 1, null, null, FIXED_CLOCK.instant());
        when(holidays.findByHolidayDateIn(anyCollection())).thenReturn(List.of(existing));
        when(holidays.save(any())).thenAnswer(inv -> inv.getArgument(0));

        String csv = """
                holiday_name,holiday_date,description,category,primary_required,standby_required,status
                New Year,2027-01-01,Duplicate date,PUBLIC,1,1,ACTIVE
                Republic Day,2027-01-26,Valid day,PUBLIC,1,1,ACTIVE
                =CMD(),bad-date,Formula injection test,PUBLIC,0,0,ACTIVE
                """;

        CalendarService.BulkImportPreview preview = service.previewBulkImport(csv, adminAuth());
        assertEquals(3, preview.totalRows());
        assertEquals(1, preview.validCount());
        assertEquals(1, preview.duplicateCount());
        assertEquals(1, preview.invalidCount());

        CalendarService.BulkImportResult result = service.commitBulkImport(csv, "SKIP", adminAuth());
        assertEquals(1, result.createdCount());
        assertEquals(1, result.skippedCount());
        assertEquals(1, result.failedCount());
        assertTrue(result.errorReportCsv().contains("\"'=CMD()\""));
    }

    @Test
    void weekendAndSaturdayHolidaysAreEligibleForCreationAndBulkImport() {
        HolidayRepository holidays = mock(HolidayRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);
        CalendarService service = new CalendarService(holidays, employees, new OrganizationAuthorization(), FIXED_CLOCK);
        when(employees.countActiveRotationEligibleOn(any())).thenReturn(10L);
        when(holidays.existsByHolidayDateAndIdNot(any(), anyLong())).thenReturn(false);
        when(holidays.findByHolidayDateIn(anyCollection())).thenReturn(List.of());
        when(holidays.save(any())).thenAnswer(inv -> {
            Holiday h = inv.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(h, "id", 101L);
            return h;
        });

        // 2027-02-07 = Sunday, 2027-02-13 = 2nd Saturday, 2027-02-27 = 4th Saturday
        Holiday sunday = service.create("Sunday Duty", LocalDate.of(2027, 2, 7), 1, 1, null, null, adminAuth());
        assertEquals(LocalDate.of(2027, 2, 7), sunday.getHolidayDate());

        String csv = """
                holiday_name,holiday_date,description,category,primary_required,standby_required,status
                Sunday Support,2027-02-07,Sunday holiday,PUBLIC,1,1,ACTIVE
                Second Saturday,2027-02-13,2nd Sat holiday,PUBLIC,1,1,ACTIVE
                Fourth Saturday,2027-02-27,4th Sat holiday,PUBLIC,1,1,ACTIVE
                """;

        CalendarService.BulkImportPreview preview = service.previewBulkImport(csv, adminAuth());
        assertEquals(3, preview.totalRows());
        assertEquals(3, preview.validCount());
        assertEquals(0, preview.duplicateCount());
        assertEquals(0, preview.invalidCount());
    }

    @Test
    void rosterPeriodCreationRejectsEmptyHolidaysWhenConfirmedAndGenerationShowsActionableError() {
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

        RosterService rosterService = new RosterService(periods, versions, slots, assignments, runs, holidays,
                employees, memberships, availability, accounts, new OrganizationAuthorization(), audit, outbox,
                jdbc, FIXED_CLOCK, datePolicy());

        when(periods.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        OrganizationService.OrganizationValidationException emptyEx = assertThrows(
                OrganizationService.OrganizationValidationException.class,
                () -> rosterService.createPeriod("RP1", "Dec", LocalDate.of(2027, 12, 1),
                        LocalDate.of(2027, 12, 31), List.of(), true, adminAuth()));
        assertTrue(emptyEx.getMessage().contains("Select at least one active holiday"));

        RosterPeriod period = new RosterPeriod("RP1", "Dec", LocalDate.of(2027, 12, 1),
                LocalDate.of(2027, 12, 31), FIXED_CLOCK.instant());
        when(periods.findByIdForUpdate(1L)).thenReturn(Optional.of(period));
        when(accounts.findByUsernameIgnoreCase("admin")).thenReturn(
                Optional.of(new UserAccount(1L, "admin", "admin@test", "hash", FIXED_CLOCK.instant())));
        when(jdbc.queryForList(anyString(), eq(Long.class), anyLong())).thenReturn(List.of());
        when(holidays.findByStatusAndHolidayDateBetweenOrderByHolidayDateAsc(any(), any(), any())).thenReturn(List.of());

        OrganizationService.OrganizationValidationException genEx = assertThrows(
                OrganizationService.OrganizationValidationException.class,
                () -> rosterService.generate(1L, "idem-key-123456", null, null, adminAuth()));
        assertTrue(genEx.getMessage().contains("This roster period has no active holidays"));
    }

    @Test
    void adminEmployeesAreExcludedFromManualDraftAssignment() {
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

        RosterService rosterService = new RosterService(periods, versions, slots, assignments, runs, holidays,
                employees, memberships, availability, accounts, new OrganizationAuthorization(), audit, outbox,
                jdbc, FIXED_CLOCK, datePolicy());

        RosterVersion version = new RosterVersion(1L, 1, null, null, 1L, FIXED_CLOCK.instant());
        when(versions.findByIdForUpdate(10L)).thenReturn(Optional.of(version));
        when(slots.findByRosterVersionIdAndHolidayIdAndSlotTypeAndSlotNumber(10L, 5L, RosterSlot.Type.PRIMARY, 1))
                .thenReturn(Optional.of(new RosterSlot(10L, 5L, RosterSlot.Type.PRIMARY, 1, FIXED_CLOCK.instant())));

        Employee adminEmp = mock(Employee.class);
        when(adminEmp.getId()).thenReturn(99L);
        when(adminEmp.getStatus()).thenReturn(Employee.Status.ACTIVE);
        when(adminEmp.getEmploymentStartDate()).thenReturn(LocalDate.of(2025, 1, 1));
        when(adminEmp.getEmploymentEndDate()).thenReturn(null);
        when(adminEmp.isRotationEligibleOn(any())).thenReturn(true);
        when(employees.findById(99L)).thenReturn(Optional.of(adminEmp));

        // Snapshot lookup
        when(jdbc.queryForList(contains("roster_holiday_requirement_snapshot"), eq(10L)))
                .thenReturn(List.of(java.util.Map.of(
                        "holiday_id", 5L,
                        "holiday_date_snapshot", java.sql.Date.valueOf(LocalDate.of(2027, 1, 1)),
                        "holiday_name_snapshot", "New Year",
                        "primary_count", 1,
                        "standby_count", 1,
                        "is_cancelled", false)));
        // Admin role check returns 1
        when(jdbc.queryForObject(contains("r.role_code = 'ADMIN'"), eq(Integer.class), eq(99L), any(), any()))
                .thenReturn(1);

        OrganizationService.OrganizationValidationException ex = assertThrows(
                OrganizationService.OrganizationValidationException.class,
                () -> rosterService.addDraftAssignment(10L, 5L, RosterSlot.Type.PRIMARY, 1, 99L,
                        "Override test", "\"0\"", adminAuth()));
        assertTrue(ex.getMessage().contains("Administrators are excluded"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void managerRoleReceivesOrgWideReplacementApprovalScope() {
        UserAccountRepository accounts = mock(UserAccountRepository.class);
        AccountAuthorityRepository authorities = mock(AccountAuthorityRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);

        ObjectProvider<UserAccountRepository> accProv = mock(ObjectProvider.class);
        ObjectProvider<AccountAuthorityRepository> authProv = mock(ObjectProvider.class);
        ObjectProvider<EmployeeRepository> empProv = mock(ObjectProvider.class);
        when(accProv.getIfAvailable()).thenReturn(accounts);
        when(authProv.getIfAvailable()).thenReturn(authorities);
        when(empProv.getIfAvailable()).thenReturn(employees);

        UserAccount mgrAccount = mock(UserAccount.class);
        when(mgrAccount.getId()).thenReturn(20L);
        when(mgrAccount.getEmployeeId()).thenReturn(200L);
        when(mgrAccount.getUsername()).thenReturn("mgr1");
        when(mgrAccount.getPasswordHash()).thenReturn("hash");
        when(mgrAccount.isActive()).thenReturn(true);
        when(mgrAccount.isLoginLocked(any())).thenReturn(false);
        when(accounts.findByUsernameIgnoreCase("mgr1")).thenReturn(Optional.of(mgrAccount));

        Employee mgrEmp = mock(Employee.class);
        when(mgrEmp.getStatus()).thenReturn(Employee.Status.ACTIVE);
        when(employees.findById(200L)).thenReturn(Optional.of(mgrEmp));

        when(authorities.effectiveRoleCodes(eq(20L), any())).thenReturn(List.of("MANAGER"));
        when(authorities.effectivePermissionCodes(eq(20L), any()))
                .thenReturn(List.of("REPLACEMENT.APPROVE", "REPLACEMENT.READ"));
        when(authorities.effectiveReplacementApprovalScopes(eq(20L), any())).thenReturn(List.of());
        when(authorities.effectiveTeamLeadTeamIds(eq(200L), any())).thenReturn(List.of());

        AccountUserDetailsService uds = new AccountUserDetailsService(
                accProv, authProv, empProv, FIXED_CLOCK, datePolicy());
        UserDetails details = uds.loadUserByUsername("mgr1");

        assertTrue(details.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_MANAGER")));
        assertTrue(details.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("SCOPE:ORG")));
        assertTrue(details.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("SCOPE:REPLACEMENT:ORGANISATION")));
    }
}
