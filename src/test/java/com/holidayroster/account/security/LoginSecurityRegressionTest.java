package com.holidayroster.account.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.holidayroster.account.application.AccountLifecycleService;
import com.holidayroster.account.application.AccountPasswordService;
import com.holidayroster.account.web.SessionController;
import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.notification.application.EmailDeliveryService;
import com.holidayroster.notification.infrastructure.NotificationOutboxRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class LoginSecurityRegressionTest {
    @Test
    void logoutInvalidatesSessionAndRemovesItsRegistryEntry() {
        SessionRegistry sessions = mock(SessionRegistry.class);
        SessionController controller = new SessionController(null, null, null, Clock.systemUTC(),
                null, sessions, null);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        request.setSession(session);

        controller.logout(request);

        assertThat(session.isInvalid()).isTrue();
        verify(sessions).removeSessionInformation(session.getId());
    }

    @Test
    void deactivationExpiresEveryRegisteredAccountSession() {
        EmployeeRepository employees = mock(EmployeeRepository.class);
        UserAccountRepository accounts = mock(UserAccountRepository.class);
        OrganizationAuthorization authorization = mock(OrganizationAuthorization.class);
        SessionRegistry sessions = mock(SessionRegistry.class);
        UserAccount account = mock(UserAccount.class);
        Employee employee = mock(Employee.class);
        var principal = User.withUsername("employee").password("hash").authorities("ROLE_MEMBER").build();
        SessionInformation activeSession = new SessionInformation(
                principal, "session-id", java.util.Date.from(Instant.now()));
        when(authorization.isOrganizationScoped(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        when(authorization.hasPermission(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(
                "ACCOUNT.STATUS.MANAGE"))).thenReturn(true);
        when(employees.findByIdForUpdate(12L)).thenReturn(Optional.of(employee));
        when(employee.getRowVersion()).thenReturn(3L);
        when(accounts.findByEmployeeId(12L)).thenReturn(Optional.of(account));
        when(account.getUsername()).thenReturn("employee");
        when(accounts.findByUsernameIgnoreCase("admin")).thenReturn(Optional.of(mock(UserAccount.class)));
        when(sessions.getAllPrincipals()).thenReturn(List.of(principal));
        when(sessions.getAllSessions(principal, false)).thenReturn(List.of(activeSession));

        AccountLifecycleService service = new AccountLifecycleService(employees, accounts,
                authorization, mock(org.springframework.jdbc.core.JdbcTemplate.class),
                new BCryptPasswordEncoder(12), mock(AuditEventRepository.class), sessions,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC),
                mock(EntityManager.class), mock(EmailDeliveryService.class),
                mock(NotificationOutboxRepository.class), mock(LoginThrottleService.class));

        service.setAccountStatus(12L, false, OrganizationService.etag(3L),
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        "admin", "n/a", List.of()));

        assertThat(activeSession.isExpired()).isTrue();
    }

    @Test
    void passwordRecoveryClearsTemporaryAccountLock() {
        UserAccount account = new UserAccount(1L, "employee", "employee@example.test",
                "old-hash", Instant.parse("2026-01-01T00:00:00Z"));
        account.activate("old-hash", Instant.parse("2026-01-01T00:00:00Z"));
        account.recordFailedLogin(Instant.parse("2026-01-01T00:01:00Z"), 1, Duration.ofMinutes(15));

        assertThat(account.isLoginLocked(Instant.parse("2026-01-01T00:02:00Z"))).isTrue();

        account.recoverPassword("new-hash",
                Instant.parse("2026-01-01T00:03:00Z"));

        assertThat(account.isLoginLocked(Instant.parse("2026-01-01T00:03:00Z"))).isFalse();
    }

    @Test
    void sessionMeWorksWithoutOnboardingData() {
        UserAccountRepository accounts = mock(UserAccountRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);
        UserAccount account = new UserAccount(1L, "employee", "employee@example.test",
                "hash", Instant.parse("2026-01-01T00:00:00Z"));
        Employee employee = mock(Employee.class);
        when(employee.getDisplayName()).thenReturn("Demo Employee");
        when(employees.findById(1L)).thenReturn(Optional.of(employee));
        when(accounts.findByUsernameIgnoreCase("employee")).thenReturn(Optional.of(account));

        SessionController controller = new SessionController(null, accounts, employees,
                Clock.systemUTC(), null, mock(SessionRegistry.class), mock(LoginThrottleService.class));
        var auth = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                "employee", "n/a",
                List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_MEMBER"),
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("CALENDAR.READ"),
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("SCOPE:OWN")));
        var csrf = new org.springframework.security.web.csrf.DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "csrf-123");

        SessionController.SessionView view = controller.me(auth, csrf);

        assertThat(view.csrfToken()).isEqualTo("csrf-123");
        assertThat(view.user().roles()).containsExactly("ROLE_MEMBER");
        assertThat(view.user().permissions()).containsExactly("CALENDAR.READ");
        assertThat(view.user().scopes()).containsExactly("SCOPE:OWN");
    }
}
