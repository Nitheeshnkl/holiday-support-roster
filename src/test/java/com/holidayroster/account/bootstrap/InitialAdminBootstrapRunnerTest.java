package com.holidayroster.account.bootstrap;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class InitialAdminBootstrapRunnerTest {

    private UserAccountRepository accounts;
    private EmployeeRepository employees;
    private BCryptPasswordEncoder passwordEncoder;
    private AuditEventRepository auditEvents;
    private EntityManager entityManager;
    private Clock clock;
    private InitialAdminBootstrapRunner runner;

    @BeforeEach
    void setUp() {
        accounts = mock(UserAccountRepository.class);
        employees = mock(EmployeeRepository.class);
        passwordEncoder = new BCryptPasswordEncoder(12);
        auditEvents = mock(AuditEventRepository.class);
        entityManager = mock(EntityManager.class);
        clock = Clock.fixed(Instant.parse("2026-11-29T04:00:00Z"), ZoneOffset.UTC);

        runner = new InitialAdminBootstrapRunner(
                accounts,
                employees,
                passwordEncoder,
                auditEvents,
                entityManager,
                clock
        );

        ReflectionTestUtils.setField(runner, "datasourceUrl", "jdbc:mysql://127.0.0.1:3306/holiday_roster_dev");
    }

    @Test
    @DisplayName("Disabled bootstrap exits immediately without interacting with repositories")
    void disabledBootstrapDoesNothing() {
        ReflectionTestUtils.setField(runner, "enabled", false);
        runner.run(new DefaultApplicationArguments());
        verifyNoInteractions(accounts, employees, auditEvents, entityManager);
    }

    @Test
    @DisplayName("Non-local database URL or non-dev database aborts bootstrap safely")
    void nonLocalDatabaseAbortsBootstrap() {
        ReflectionTestUtils.setField(runner, "enabled", true);
        // Case A: remote host with matching DB name
        ReflectionTestUtils.setField(runner, "datasourceUrl", "jdbc:mysql://prod-server.internal:3306/holiday_roster_dev");
        runner.run(new DefaultApplicationArguments());
        verifyNoInteractions(accounts, employees, auditEvents, entityManager);

        // Case B: local host with different DB name
        ReflectionTestUtils.setField(runner, "datasourceUrl", "jdbc:mysql://127.0.0.1:3306/production_roster");
        runner.run(new DefaultApplicationArguments());
        verifyNoInteractions(accounts, employees, auditEvents, entityManager);
    }

    @Test
    @DisplayName("Existing accounts aborts bootstrap to prevent duplicate or overwrite")
    void existingAccountsSkipsBootstrap() {
        ReflectionTestUtils.setField(runner, "enabled", true);
        when(accounts.count()).thenReturn(1L);

        runner.run(new DefaultApplicationArguments());

        verify(accounts).count();
        verifyNoMoreInteractions(accounts);
        verifyNoInteractions(employees, auditEvents, entityManager);
    }

    @Test
    @DisplayName("Missing credentials in environment skips bootstrap safely")
    void missingCredentialsSkipsBootstrap() {
        ReflectionTestUtils.setField(runner, "enabled", true);
        when(accounts.count()).thenReturn(0L);
        ReflectionTestUtils.setField(runner, "adminUsername", "");
        ReflectionTestUtils.setField(runner, "adminEmail", "");
        ReflectionTestUtils.setField(runner, "adminPassword", "");

        runner.run(new DefaultApplicationArguments());

        verify(accounts).count();
        verifyNoMoreInteractions(accounts);
        verifyNoInteractions(employees, auditEvents, entityManager);
    }

    @Test
    @DisplayName("Password violating minimum length (<12) is rejected")
    void shortPasswordThrowsException() {
        ReflectionTestUtils.setField(runner, "enabled", true);
        when(accounts.count()).thenReturn(0L);
        ReflectionTestUtils.setField(runner, "adminUsername", "admin");
        ReflectionTestUtils.setField(runner, "adminEmail", "admin@company.local");
        ReflectionTestUtils.setField(runner, "adminPassword", "Short#1");

        assertThatThrownBy(() -> runner.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be between 12 characters and 72 UTF-8 bytes");
    }

    @Test
    @DisplayName("Password violating maximum length (>72 UTF-8 bytes) is rejected")
    void overlyLongPasswordThrowsException() {
        ReflectionTestUtils.setField(runner, "enabled", true);
        when(accounts.count()).thenReturn(0L);
        ReflectionTestUtils.setField(runner, "adminUsername", "admin");
        ReflectionTestUtils.setField(runner, "adminEmail", "admin@company.local");
        String longPassword = "A".repeat(73);
        ReflectionTestUtils.setField(runner, "adminPassword", longPassword);

        assertThatThrownBy(() -> runner.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be between 12 characters and 72 UTF-8 bytes");
    }

    @Test
    @DisplayName("Valid credentials provision Employee, UserAccount, ADMIN role, and AuditEvent")
    void validCredentialsProvisionsAdminSuccessfully() {
        ReflectionTestUtils.setField(runner, "enabled", true);
        when(accounts.count()).thenReturn(0L);
        ReflectionTestUtils.setField(runner, "adminUsername", "admin");
        ReflectionTestUtils.setField(runner, "adminEmail", "admin@company.local");
        ReflectionTestUtils.setField(runner, "adminPassword", "SecureAdminPass#2026");
        ReflectionTestUtils.setField(runner, "adminName", "Asha Rao");

        Employee savedEmp = mock(Employee.class);
        when(savedEmp.getId()).thenReturn(101L);
        when(employees.save(any(Employee.class))).thenReturn(savedEmp);

        UserAccount savedAcc = mock(UserAccount.class);
        when(savedAcc.getId()).thenReturn(1L);
        when(savedAcc.getUsername()).thenReturn("admin");
        when(accounts.save(any(UserAccount.class))).thenReturn(savedAcc);

        Query mockQuery = mock(Query.class);
        when(mockQuery.setParameter(anyString(), any())).thenReturn(mockQuery);
        when(mockQuery.executeUpdate()).thenReturn(1);
        when(entityManager.createNativeQuery(anyString())).thenReturn(mockQuery);

        runner.run(new DefaultApplicationArguments());

        // Verify Employee saved
        ArgumentCaptor<Employee> empCaptor = ArgumentCaptor.forClass(Employee.class);
        verify(employees).save(empCaptor.capture());
        Employee emp = empCaptor.getValue();
        assertThat(emp.getEmployeeCode()).isEqualTo("ADMIN01");
        assertThat(emp.getFirstName()).isEqualTo("Asha");
        assertThat(emp.getLastName()).isEqualTo("Rao");
        assertThat(emp.getWorkEmail()).isEqualTo("admin@company.local");

        // Verify Account saved
        ArgumentCaptor<UserAccount> accCaptor = ArgumentCaptor.forClass(UserAccount.class);
        verify(accounts).save(accCaptor.capture());
        UserAccount acc = accCaptor.getValue();
        assertThat(acc.getUsername()).isEqualTo("admin");
        assertThat(acc.getEmail()).isEqualTo("admin@company.local");
        assertThat(acc.isActive()).isTrue();
        assertThat(passwordEncoder.matches("SecureAdminPass#2026", acc.getPasswordHash())).isTrue();

        // Verify Role assignment query executed
        verify(entityManager).createNativeQuery(contains("FROM app_role r WHERE r.role_code = 'ADMIN'"));

        // Verify AuditEvent appended
        verify(auditEvents).append(
                eq(1L),
                eq("SYSTEM"),
                eq("ADMIN_BOOTSTRAP"),
                eq("USER_ACCOUNT"),
                eq(1L),
                any(),
                eq("Initial administrator bootstrap completed"),
                any(),
                isNull(),
                contains("username=admin"),
                eq("BOOTSTRAP"),
                any()
        );
    }
}
