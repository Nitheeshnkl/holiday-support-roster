package com.holidayroster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.availability.infrastructure.AvailabilityRepository;
import com.holidayroster.calendar.application.RecurringHolidayPolicy;
import com.holidayroster.calendar.infrastructure.HolidayRepository;
import com.holidayroster.handover.application.HandoverService;
import com.holidayroster.handover.infrastructure.HandoverItemRepository;
import com.holidayroster.handover.infrastructure.HandoverReportRepository;
import com.holidayroster.handover.web.HandoverController;
import com.holidayroster.notification.infrastructure.NotificationOutboxRepository;
import com.holidayroster.organization.application.OrganizationBusinessDatePolicy;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.TeamMembershipRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.replacement.application.ReplacementService;
import com.holidayroster.replacement.domain.ReplacementDecision;
import com.holidayroster.authorization.infrastructure.ApprovalAuthorityGrantRepository;
import com.holidayroster.replacement.infrastructure.ReplacementDecisionRepository;
import com.holidayroster.replacement.infrastructure.ReplacementRequestRepository;
import com.holidayroster.replacement.infrastructure.StandbyVacancyRepository;
import com.holidayroster.replacement.web.ReplacementController;
import com.holidayroster.replacement.infrastructure.AssignmentChangeRepository;
import com.holidayroster.roster.infrastructure.AssignmentRepository;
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
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class Phase14AuthorizationAlignmentTest {

    private final OrganizationAuthorization authorization = new OrganizationAuthorization();

    @Test
    void handoverDeniesAdminAndManagerWhileAllowingTeamLeadAndMember() {
        HandoverReportRepository reports = mock(HandoverReportRepository.class);
        UserAccountRepository accounts = mock(UserAccountRepository.class);
        when(reports.findVisible(any(), any(), any(), any(), any())).thenReturn(Page.empty());
        UserAccount tlAccount = new UserAccount(10L, "dev_tl", "tl@example.test", "hash", Instant.now());
        UserAccount memberAccount = new UserAccount(11L, "dev_member", "member@example.test", "hash", Instant.now());
        when(accounts.findByUsernameIgnoreCase("dev_tl")).thenReturn(Optional.of(tlAccount));
        when(accounts.findByUsernameIgnoreCase("dev_member")).thenReturn(Optional.of(memberAccount));

        HandoverService service = new HandoverService(
                reports, mock(HandoverItemRepository.class), mock(AssignmentRepository.class),
                mock(RosterVersionRepository.class), mock(RosterSlotRepository.class),
                accounts, mock(EmployeeRepository.class), mock(TeamMembershipRepository.class),
                authorization, mock(AuditEventRepository.class), Clock.systemUTC());

        var admin = new UsernamePasswordAuthenticationToken("dev_admin", "n/a", List.of(
                new SimpleGrantedAuthority("ROLE_ADMIN"),
                new SimpleGrantedAuthority("SCOPE:ORG"),
                new SimpleGrantedAuthority("HANDOVER.READ"),
                new SimpleGrantedAuthority("HANDOVER.CREATE")));
        var manager = new UsernamePasswordAuthenticationToken("dev_manager", "n/a", List.of(
                new SimpleGrantedAuthority("ROLE_MANAGER"),
                new SimpleGrantedAuthority("SCOPE:ORG"),
                new SimpleGrantedAuthority("HANDOVER.READ"),
                new SimpleGrantedAuthority("HANDOVER.CREATE")));
        var teamLead = new UsernamePasswordAuthenticationToken("dev_tl", "n/a", List.of(
                new SimpleGrantedAuthority("ROLE_TEAM_LEAD"),
                new SimpleGrantedAuthority("SCOPE:OWN:10"),
                new SimpleGrantedAuthority("HANDOVER.READ")));
        var member = new UsernamePasswordAuthenticationToken("dev_member", "n/a", List.of(
                new SimpleGrantedAuthority("ROLE_MEMBER"),
                new SimpleGrantedAuthority("SCOPE:OWN:11"),
                new SimpleGrantedAuthority("HANDOVER.READ")));

        assertThatThrownBy(() -> service.list(null, 0, 25, admin)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.list(null, 0, 25, manager)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.create(1L, null, "Summary", List.of(), admin))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.create(1L, null, "Summary", List.of(), manager))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(service.list(null, 0, 25, teamLead)).isEmpty();
        assertThat(service.list(null, 0, 25, member)).isEmpty();

        PreAuthorize controllerAuth = HandoverController.class.getAnnotation(PreAuthorize.class);
        assertThat(controllerAuth).isNotNull();
        assertThat(controllerAuth.value()).contains("!hasRole('ADMIN')").contains("!hasRole('MANAGER')");
    }

    @Test
    void replacementApprovalDeniesAdminTeamLeadAndMemberAtControllerAndService() throws Exception {
        ReplacementService service = new ReplacementService(
                mock(ReplacementRequestRepository.class), mock(StandbyVacancyRepository.class),
                mock(ReplacementDecisionRepository.class), mock(AssignmentChangeRepository.class),
                mock(ApprovalAuthorityGrantRepository.class), mock(AssignmentRepository.class),
                mock(RosterSlotRepository.class), mock(RosterVersionRepository.class),
                mock(RosterPeriodRepository.class), mock(HolidayRepository.class),
                mock(EmployeeRepository.class), mock(TeamMembershipRepository.class),
                mock(AvailabilityRepository.class), mock(UserAccountRepository.class),
                authorization, mock(AuditEventRepository.class),
                mock(NotificationOutboxRepository.class), mock(JdbcTemplate.class),
                Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC),
                mock(OrganizationBusinessDatePolicy.class));

        var decisionInput = new ReplacementService.DecisionInput(
                ReplacementDecision.Value.REJECTED, null, "Not authorized");

        for (String role : List.of("ROLE_ADMIN", "ROLE_TEAM_LEAD", "ROLE_MEMBER")) {
            var actor = new UsernamePasswordAuthenticationToken("user-" + role, "n/a", List.of(
                    new SimpleGrantedAuthority(role),
                    new SimpleGrantedAuthority("SCOPE:ORG"),
                    new SimpleGrantedAuthority("REPLACEMENT.APPROVE")));
            assertThatThrownBy(() -> service.candidates(1L, 0, 25, actor))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> service.decide(1L, decisionInput, "\"0\"", "idem-" + role, actor))
                    .isInstanceOf(AccessDeniedException.class);
        }

        PreAuthorize candidatesAuth = ReplacementController.class
                .getMethod("candidates", long.class, int.class, int.class,
                        org.springframework.security.core.Authentication.class)
                .getAnnotation(PreAuthorize.class);
        PreAuthorize decideAuth = ReplacementController.class
                .getMethod("decide", long.class, ReplacementController.DecisionInput.class, String.class,
                        String.class, org.springframework.security.core.Authentication.class)
                .getAnnotation(PreAuthorize.class);
        assertThat(candidatesAuth).isNotNull();
        assertThat(candidatesAuth.value()).contains("hasRole('MANAGER')").contains("!hasRole('ADMIN')");
        assertThat(decideAuth).isNotNull();
        assertThat(decideAuth.value()).contains("hasRole('MANAGER')").contains("!hasRole('ADMIN')");
    }

    @Test
    void january2027RecurringHolidayPolicyMatchesOfficeCalendar() {
        for (int day : List.of(3, 9, 10, 17, 23, 24, 31)) {
            assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2027, 1, day)))
                    .as("2027-01-%02d should be recurring holiday", day)
                    .isTrue();
        }
        for (int day : List.of(2, 16, 30)) {
            assertThat(RecurringHolidayPolicy.isRecurringHoliday(LocalDate.of(2027, 1, day)))
                    .as("2027-01-%02d (1st/3rd/5th Sat) should be working day", day)
                    .isFalse();
        }
    }
}
