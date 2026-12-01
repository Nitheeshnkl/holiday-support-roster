package com.holidayroster;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.holidayroster.account.bootstrap.DevRoleAccountsRunner;
import com.holidayroster.account.web.DevAccountsController;
import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.TeamLeadAssignmentRepository;
import com.holidayroster.organization.infrastructure.TeamMembershipRepository;
import com.holidayroster.organization.infrastructure.TeamRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class DevRoleAccountsRunnerTest {

    @Test
    void devProvisionerAndControllerAreRestrictedToLocalProfile() {
        Profile runnerProfile = DevRoleAccountsRunner.class.getAnnotation(Profile.class);
        assertNotNull(runnerProfile);
        assertTrue(Arrays.asList(runnerProfile.value()).contains("local"));
        assertEquals(1, runnerProfile.value().length);

        Profile controllerProfile = DevAccountsController.class.getAnnotation(Profile.class);
        assertNotNull(controllerProfile);
        assertTrue(Arrays.asList(controllerProfile.value()).contains("local"));
        assertEquals(1, controllerProfile.value().length);
    }

    @Test
    void runnerAbortsOutsideLocalDatabaseOrWhenDisabled() {
        UserAccountRepository accounts = mock(UserAccountRepository.class);
        EmployeeRepository employees = mock(EmployeeRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        TeamMembershipRepository memberships = mock(TeamMembershipRepository.class);
        TeamLeadAssignmentRepository teamLeads = mock(TeamLeadAssignmentRepository.class);
        AuditEventRepository audit = mock(AuditEventRepository.class);
        EntityManager em = mock(EntityManager.class);

        DevRoleAccountsRunner runner = new DevRoleAccountsRunner(
                accounts, employees, teams, memberships, teamLeads,
                new BCryptPasswordEncoder(), audit, em,
                Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC));

        // Disabled by default
        ReflectionTestUtils.setField(runner, "enabled", false);
        ReflectionTestUtils.setField(runner, "datasourceUrl", "jdbc:mysql://localhost:3306/holiday_roster_dev");
        ReflectionTestUtils.setField(runner, "devPassword", "DevRoster#2026!");
        runner.run(new DefaultApplicationArguments());
        verifyNoInteractions(accounts, employees, teams);

        // Non-local DB URL
        ReflectionTestUtils.setField(runner, "enabled", true);
        ReflectionTestUtils.setField(runner, "datasourceUrl", "jdbc:mysql://prod-db.company.com:3306/holiday_roster_prod");
        runner.run(new DefaultApplicationArguments());
        verifyNoInteractions(accounts, employees, teams);
    }
}
