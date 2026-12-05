package com.holidayroster;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.authorization.infrastructure.ApprovalAuthorityGrantRepository;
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
import com.holidayroster.replacement.application.ReplacementService;
import com.holidayroster.replacement.infrastructure.AssignmentChangeRepository;
import com.holidayroster.replacement.infrastructure.ReplacementDecisionRepository;
import com.holidayroster.replacement.infrastructure.ReplacementRequestRepository;
import com.holidayroster.replacement.infrastructure.StandbyVacancyRepository;
import com.holidayroster.roster.application.RosterService;
import com.holidayroster.roster.domain.Assignment;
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
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FinalRefinementTests {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2027-01-05T09:00:00Z"), ZoneOffset.UTC);

    private static Authentication orgAuth(String... permissions) {
        var authorities = new java.util.ArrayList<SimpleGrantedAuthority>();
        authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
        authorities.add(new SimpleGrantedAuthority("SCOPE:ORG"));
        for (String p : permissions) {
            authorities.add(new SimpleGrantedAuthority(p));
            authorities.add(new SimpleGrantedAuthority("PERM:" + p));
        }
        return new org.springframework.security.authentication.TestingAuthenticationToken("mgr1", "n/a", authorities);
    }

    private static OrganizationBusinessDatePolicy datePolicy() {
        OrganizationBusinessDatePolicy policy = mock(OrganizationBusinessDatePolicy.class);
        when(policy.today()).thenReturn(LocalDate.of(2027, 1, 5));
        return policy;
    }

    @Test
    void createPeriodDeduplicatesOverlappingRecurringDateAndCreatesMissingOnes() throws Exception {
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

        UserAccount mgr = mock(UserAccount.class);
        when(mgr.getId()).thenReturn(1L);
        when(accounts.findByUsernameIgnoreCase("mgr1")).thenReturn(Optional.of(mgr));

        when(periods.existsByPeriodCodeIgnoreCase("JAN-2027")).thenReturn(false);
        when(periods.existsOverlappingPeriod(any(), any())).thenReturn(false);
        when(periods.saveAndFlush(any(RosterPeriod.class))).thenAnswer(inv -> {
            RosterPeriod p = inv.getArgument(0);
            var idField = RosterPeriod.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(p, 55L);
            return p;
        });

        LocalDate existingSunday = LocalDate.of(2027, 1, 3);
        LocalDate newSecondSat = LocalDate.of(2027, 1, 9);
        Holiday existingHol = new Holiday("New Year Weekend", existingSunday, 1, 1, null, null, FIXED_CLOCK.instant());
        var hIdField = Holiday.class.getDeclaredField("id");
        hIdField.setAccessible(true);
        hIdField.set(existingHol, 101L);

        when(holidays.findByHolidayDate(existingSunday)).thenReturn(Optional.of(existingHol));
        when(holidays.findByHolidayDate(newSecondSat)).thenReturn(Optional.empty());
        when(holidays.saveAndFlush(any(Holiday.class))).thenAnswer(inv -> {
            Holiday h = inv.getArgument(0);
            hIdField.set(h, 102L);
            return h;
        });
        Holiday secondSatHol = new Holiday("Second Saturday", "Confirmed", "SECOND_SATURDAY_RECURRING",
                newSecondSat, 1, 1, null, null, Holiday.Status.ACTIVE, FIXED_CLOCK.instant());
        hIdField.set(secondSatHol, 102L);
        when(holidays.findByIdInAndStatusOrderByHolidayDateAsc(List.of(101L, 102L), Holiday.Status.ACTIVE))
                .thenReturn(List.of(existingHol, secondSatHol));

        RosterPeriod created = rosterService.createPeriod(
                "JAN-2027", "January 2027",
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31),
                List.of(), List.of(existingSunday, newSecondSat), true,
                orgAuth("ROSTER.GENERATE"));

        assertEquals(55L, created.getId());
        verify(holidays, times(1)).saveAndFlush(any(Holiday.class));
        verify(jdbc, times(2)).update(contains("insert ignore into roster_period_holiday"), eq(55L), anyLong(), any());
    }

    @Test
    void historicalAssignmentWithoutExplanationReturnsUnavailableMessage() throws Exception {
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

        Assignment a = new Assignment(1L, 2L, 3L, 4L, Assignment.Origin.AUTO, null, 9L, null, null, FIXED_CLOCK.instant());
        when(assignments.findById(77L)).thenReturn(Optional.of(a));
        when(slots.findById(1L)).thenReturn(Optional.of(new RosterSlot(2L, 3L, RosterSlot.Type.PRIMARY, 1, FIXED_CLOCK.instant())));
        when(versions.findById(2L)).thenReturn(Optional.of(new RosterVersion(1L, 3, null, null, 1L, FIXED_CLOCK.instant())));
        when(holidays.findById(3L)).thenReturn(Optional.of(new Holiday("Test Holiday", LocalDate.of(2027, 1, 10), 1, 1, null, null, FIXED_CLOCK.instant())));
        Employee emp = new Employee("EMP1", "Jane", "Doe", "jane@example.com", LocalDate.of(2026, 1, 1), null,
                LocalDate.of(2026, 1, 1), null, FIXED_CLOCK.instant());
        when(employees.findById(4L)).thenReturn(Optional.of(emp));
        when(explanationRepo.findByAssignmentId(77L)).thenReturn(Optional.empty());

        RosterService.AssignmentExplanationView view = rosterService.getAssignmentExplanation(77L, orgAuth("ROSTER.READ"));
        assertFalse(view.available());
        assertEquals("Explanation unavailable for this historical assignment", view.unavailableMessage());
        assertTrue(view.selectionReasons().isEmpty());
    }

    @Test
    void replacementCreateRejectsYesterdayValidation() throws Exception {
        ReplacementRequestRepository requests = mock(ReplacementRequestRepository.class);
        StandbyVacancyRepository vacancies = mock(StandbyVacancyRepository.class);
        ReplacementDecisionRepository decisions = mock(ReplacementDecisionRepository.class);
        AssignmentChangeRepository changes = mock(AssignmentChangeRepository.class);
        ApprovalAuthorityGrantRepository grants = mock(ApprovalAuthorityGrantRepository.class);
        AssignmentRepository assignments = mock(AssignmentRepository.class);
        RosterSlotRepository slots = mock(RosterSlotRepository.class);
        RosterVersionRepository versions = mock(RosterVersionRepository.class);
        RosterPeriodRepository periods = mock(RosterPeriodRepository.class);
        HolidayRepository holidays = mock(HolidayRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);
        TeamMembershipRepository memberships = mock(TeamMembershipRepository.class);
        AvailabilityRepository availability = mock(AvailabilityRepository.class);
        UserAccountRepository accounts = mock(UserAccountRepository.class);
        AuditEventRepository audit = mock(AuditEventRepository.class);
        NotificationOutboxRepository outbox = mock(NotificationOutboxRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);

        ReplacementService service = new ReplacementService(
                requests, vacancies, decisions, changes, grants, assignments, slots, versions, periods,
                holidays, employees, memberships, availability, accounts, new OrganizationAuthorization(),
                audit, outbox, jdbc, FIXED_CLOCK, datePolicy());

        UserAccount requester = mock(UserAccount.class);
        when(requester.getId()).thenReturn(10L);
        when(requester.getEmployeeId()).thenReturn(20L);
        when(accounts.findByUsernameIgnoreCase("emp1")).thenReturn(Optional.of(requester));

        Assignment original = new Assignment(1L, 2L, 3L, 20L, Assignment.Origin.AUTO, null, 1L, null, null, FIXED_CLOCK.instant());
        var idF = Assignment.class.getDeclaredField("id");
        idF.setAccessible(true);
        idF.set(original, 50L);
        original.publish(FIXED_CLOCK.instant());
        when(assignments.findByIdForUpdate(50L)).thenReturn(Optional.of(original));

        RosterSlot slot = new RosterSlot(2L, 3L, RosterSlot.Type.PRIMARY, 1, FIXED_CLOCK.instant());
        when(slots.findById(1L)).thenReturn(Optional.of(slot));

        RosterVersion version = new RosterVersion(1L, 1, null, null, 1L, FIXED_CLOCK.instant());
        var vId = RosterVersion.class.getDeclaredField("id");
        vId.setAccessible(true);
        vId.set(version, 2L);
        var vStatus = RosterVersion.class.getDeclaredField("status");
        vStatus.setAccessible(true);
        vStatus.set(version, RosterVersion.Status.PUBLISHED);
        when(versions.findByIdForUpdate(2L)).thenReturn(Optional.of(version));

        when(requests.findByIdempotencyKey(any())).thenReturn(Optional.empty());
        when(requests.existsByOriginalAssignmentIdAndRequestStatusIn(eq(50L), any())).thenReturn(false);

        Holiday yesterdayHol = new Holiday("Yesterday Holiday", LocalDate.of(2027, 1, 4), 1, 1, null, null, FIXED_CLOCK.instant());
        var hId = Holiday.class.getDeclaredField("id");
        hId.setAccessible(true);
        hId.set(yesterdayHol, 3L);
        when(holidays.findById(3L)).thenReturn(Optional.of(yesterdayHol));
        when(jdbc.query(contains("holiday_date_snapshot"),
                any(org.springframework.jdbc.core.ResultSetExtractor.class), eq(2L), eq(3L)))
                .thenReturn(LocalDate.of(2027, 1, 4));

        Authentication empAuth = new org.springframework.security.authentication.TestingAuthenticationToken(
                "emp1", "n/a", List.of(
                        new SimpleGrantedAuthority("ROLE_MEMBER"),
                        new SimpleGrantedAuthority("REPLACEMENT.REQUEST_OWN"),
                        new SimpleGrantedAuthority("PERM:REPLACEMENT.REQUEST_OWN")));

        OrganizationService.OrganizationValidationException ex = assertThrows(
                OrganizationService.OrganizationValidationException.class,
                () -> service.create(50L, "Family emergency", "idem-key-yesterday-001", empAuth));
        assertTrue(ex.getMessage().contains("Past holiday assignments"));
    }

    @Test
    void employeeBulkImportPreviewSetsRotationEligibility() throws Exception {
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

        Team teamA = new Team("TEAM-A", "Team Alpha", LocalDate.of(2026, 1, 1), FIXED_CLOCK.instant());
        var tId = Team.class.getDeclaredField("id");
        tId.setAccessible(true);
        tId.set(teamA, 11L);
        when(teams.findByNormalizedCodeIn(Set.of("TEAM-A"))).thenReturn(List.of(teamA));
        when(employees.findExistingEmployeeCodes(any())).thenReturn(List.of());
        when(employees.findExistingEmployeeEmails(any())).thenReturn(List.of());

        String csv = """
                employee_code,first_name,last_name,email,role,team_code,team_lead_team_codes,employment_start_date,employment_end_date,status,rotation_eligible,rotation_start_date,rotation_end_date,team_membership_start_date,team_membership_end_date
                EMP100,Alice,Tester,alice@example.com,MEMBER,TEAM-A,,2027-01-01,,ACTIVE,true,2027-01-01,,2027-01-01,
                EMP101,Bob,Admin,bob@example.com,ADMIN,,,2027-01-01,,ACTIVE,false,,,,
                EMP102,Carol,OptOut,carol@example.com,MEMBER,TEAM-A,,2027-01-01,,ACTIVE,false,,,,
                """;

        var preview = orgService.previewEmployeeBulkImport(csv, orgAuth("ORG.USER.MANAGE"));
        assertEquals(3, preview.validCount());
        assertTrue(preview.rows().get(0).rotationEligible());
        assertTrue(preview.rows().get(0).manualAssignmentEligible());
        assertTrue(preview.rows().get(0).autoAssignmentEligible());
        assertFalse(preview.rows().get(1).rotationEligible());
        assertFalse(preview.rows().get(1).manualAssignmentEligible());
        assertFalse(preview.rows().get(2).rotationEligible());
        assertTrue(preview.rows().get(2).eligibilityReason().contains("rotation_eligible is false"));
    }
}
