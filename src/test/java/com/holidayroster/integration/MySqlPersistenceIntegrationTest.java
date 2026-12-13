package com.holidayroster.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.holidayroster.RosterApplication;
import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.account.infrastructure.AccountAuthorityRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import com.holidayroster.account.security.LoginThrottleService;
import com.holidayroster.account.application.AccountLifecycleService;
import com.holidayroster.history.application.DutyHistoryService;
import com.holidayroster.replacement.application.ReplacementService;
import com.holidayroster.replacement.infrastructure.ReplacementRequestRepository;
import com.holidayroster.roster.application.RosterService;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.Team;
import com.holidayroster.organization.domain.TeamLeadAssignment;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.TeamLeadAssignmentRepository;
import com.holidayroster.organization.infrastructure.TeamRepository;
import com.holidayroster.notification.infrastructure.NotificationDeliveryRepository;
import com.holidayroster.notification.infrastructure.NotificationOutboxRepository;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import jakarta.persistence.EntityManager;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.core.env.Environment;
import tools.jackson.databind.json.JsonMapper;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import com.github.dockerjava.api.command.InspectContainerResponse;

@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
@SpringBootTest(classes = RosterApplication.class, webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@Import(MySqlPersistenceIntegrationTest.MySqlTestMigrationConfiguration.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MySqlPersistenceIntegrationTest {

    private static final String DATABASE = "holiday_roster_dev";
    private static final String MIGRATION_PASSWORD = randomSecret();
    private static final String APP_PASSWORD = randomSecret();

    static final class RosterMySQLContainer extends MySQLContainer<RosterMySQLContainer> {

        RosterMySQLContainer() {
            super("mysql:9.7.1");
        }

        @Override
        protected void containerIsStarted(InspectContainerResponse containerInfo) {
            try (Connection connection = DriverManager.getConnection(
                    getJdbcUrl(), "root", getPassword());
                 Statement statement = connection.createStatement()) {
                statement.execute("CREATE USER 'roster_app'@'%' IDENTIFIED BY '" + APP_PASSWORD + "'");
                statement.execute("GRANT SELECT, INSERT ON `" + DATABASE + "`.* TO 'roster_app'@'%'");
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not provision isolated integration-test principals.", exception);
            }
        }
    }

    @Container
    static final RosterMySQLContainer MYSQL = new RosterMySQLContainer()
            .withDatabaseName(DATABASE)
            .withUsername("roster_migrator")
            .withPassword(MIGRATION_PASSWORD);

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Flyway flyway;

    @Autowired
    AuditEventRepository auditEvents;

    @Autowired
    NotificationOutboxRepository outbox;

    @Autowired
    NotificationDeliveryRepository deliveries;

    @Autowired
    EmployeeRepository employees;

    @Autowired
    TeamRepository teams;

    @Autowired
    TeamLeadAssignmentRepository teamLeads;

    @Autowired
    ReplacementRequestRepository replacementRequests;

    @Autowired
    AccountAuthorityRepository accountAuthorities;

    @Autowired
    DutyHistoryService dutyHistory;

    @Autowired
    LoginThrottleService loginThrottle;

    @Autowired
    AccountLifecycleService accountLifecycle;

    @Autowired
    UserAccountRepository userAccounts;

    @Autowired
    OrganizationAuthorization authorization;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JsonMapper jsonMapper;

    @Autowired
    AuthenticationManager authenticationManager;

    @Autowired
    BCryptPasswordEncoder passwordEncoder;

    @Autowired
    Environment environment;

    @Autowired
    ReplacementService replacementService;

    @Autowired
    RosterService rosterService;

    @Autowired
    OrganizationService organizationService;

    @Autowired
    EntityManager entityManager;

    @Configuration(proxyBeanMethods = false)
    static class MySqlTestMigrationConfiguration {
        @Bean
        FlywayMigrationStrategy migrateThenGrantRuntimeTableUpdates() {
            return flyway -> {
                flyway.migrate();
                grantRuntimeTableUpdates();
            };
        }
    }

    static void grantRuntimeTableUpdates() {
        try (Connection connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), "root", MYSQL.getPassword());
             Statement statement = connection.createStatement()) {
            for (String table : new String[] {
                    "organisation_setting", "employee", "team", "team_membership",
                    "team_lead_assignment", "user_account", "account_action_token", "user_role_assignment", "holiday", "availability_record",
                    "notification_outbox", "roster_period", "roster_version", "generation_run", "assignment",
                    "roster_holiday_requirement_snapshot", "approval_authority_grant",
                    "replacement_request", "standby_vacancy",
                    "login_throttle_bucket"
            }) {
                statement.execute("GRANT UPDATE ON `" + DATABASE + "`." + table + " TO 'roster_app'@'%'");
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not grant the runtime principal its post-migration table privileges.", exception);
        }
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", MYSQL::getJdbcUrl);
        properties.add("DB_APP_USERNAME", () -> "roster_app");
        properties.add("DB_APP_PASSWORD", () -> APP_PASSWORD);
        properties.add("DB_MIGRATION_URL", MYSQL::getJdbcUrl);
        properties.add("DB_MIGRATION_USERNAME", MYSQL::getUsername);
        properties.add("DB_MIGRATION_PASSWORD", MYSQL::getPassword);
        properties.add("SESSION_COOKIE_SECURE", () -> "false");
        properties.add("app.organization.timezone", () -> "UTC");
        properties.add("security.login-throttle.hmac-secret",
                () -> "integration-only-hmac-secret-not-for-production-32-bytes");
        properties.add("security.login-throttle.account-max-attempts", () -> "40");
        properties.add("security.login-throttle.ip-max-attempts", () -> "5");
        properties.add("security.login-throttle.account-failure-threshold", () -> "10");
        properties.add("security.login-throttle.window-seconds", () -> "300");
        properties.add("security.login-throttle.base-delay-ms", () -> "250");
        properties.add("security.login-throttle.max-delay-ms", () -> "1000");
        properties.add("security.login-throttle.account-lock-seconds", () -> "900");
        properties.add("security.login-throttle.ip-block-seconds", () -> "10");
        properties.add("security.password-reset-throttle.window-seconds", () -> "300");
        properties.add("security.password-reset-throttle.email-max-attempts", () -> "2");
        properties.add("security.password-reset-throttle.ip-max-attempts", () -> "10");
        properties.add("app.public-base-url", () -> "https://roster.example.test");
    }

    @Test
    @Order(1)
    void forwardMigrationsCreateOrganizationSchemaAndSequenceAccountForeignKeysAfterAccountTable() {
        var applied = Arrays.stream(flyway.info().applied())
                .filter(migration -> migration.getVersion() != null)
                .toList();
        assertThat(applied).hasSize(30);
        assertThat(applied).extracting(migration -> migration.getVersion().getVersion())
                .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12",
                        "13", "14", "15", "16", "17", "18", "19", "20", "21", "22", "23", "24", "25", "26",
                        "27", "28", "29", "30");
        assertThat(applied).allSatisfy(migration -> assertThat(migration.getState()).isEqualTo(MigrationState.SUCCESS));

        assertTableExists("audit_event");
        assertTableExists("notification_outbox");
        assertTableExists("notification_delivery");
        assertTableExists("organisation_setting");
        assertTableExists("employee");
        assertTableExists("team");
        assertTableExists("team_membership");
        assertTableExists("team_lead_assignment");
        assertTableExists("user_account");
        assertTableExists("account_action_token");
        assertTableExists("roster_period");
        assertTableExists("roster_version");
        assertTableExists("roster_slot");
        assertTableExists("assignment");
        assertTableExists("generation_run");
        assertTableExists("standby_activation");
        assertTableExists("handover_report");
        assertTableExists("handover_item");
        assertTableExists("approval_authority_grant");
        assertTableExists("replacement_request");
        assertTableExists("standby_vacancy");
        assertTableExists("login_throttle_bucket");
        assertTableExists("replacement_decision");
        assertTableExists("assignment_change");
        assertTableExists("app_role");
        assertTableExists("permission");
        assertTableExists("role_permission");
        assertTableExists("user_role_assignment");
        assertTableExists("holiday");
        assertTableExists("availability_record");
        assertTableExists("roster_period_holiday");
        assertIndexExists("audit_event", "ix_audit_event_target_time");
        assertIndexExists("notification_outbox", "uk_notification_outbox_event_key");
        assertIndexExists("notification_delivery", "uk_notification_delivery_attempt");
        assertIndexExists("employee", "uq_employee_work_email");
        assertConstraintExists("audit_event", "ck_audit_event_actor_type");
        assertConstraintExists("notification_outbox", "ck_notification_outbox_delivery_status");
        assertConstraintExists("notification_delivery", "ck_notification_delivery_channel");
        assertThat(userAccountReferenceCount()).isEqualTo(2);
        assertThat(teamLeadAccountReferenceCount()).isEqualTo(1);
        assertThat(columnIsNullable("team_lead_assignment", "assigned_by_user_account_id")).isTrue();
        assertThat(columnExists("team_lead_assignment", "row_version")).isTrue();
        assertThat(columnIsNullable("employee", "work_email")).isFalse();
        assertThat(columnIsNullable("employee", "employment_start_date")).isTrue();
        assertThat(columnLength("team", "team_name")).isEqualTo(160);
        assertConstraintExists("availability_record", "ck_availability_dates");
        assertConstraintExists("availability_record", "ck_availability_status");
        assertIndexExists("availability_record", "ix_availability_employee_interval");
        assertThat(replacementRequests.findVisible(null, 999L, 999L, PageRequest.of(0, 10)).getTotalElements())
                .isZero();
        assertThat(accountAuthorities.effectiveReplacementApprovalScopes(
                999L, java.time.LocalDate.of(2026, 12, 1))).isEmpty();
        var historyCaller = new UsernamePasswordAuthenticationToken("integration", "n/a", java.util.List.of(
                new SimpleGrantedAuthority("DUTY.REPORT.READ"), new SimpleGrantedAuthority("SCOPE:ORG")));
        assertThat(dutyHistory.list(null, null, null, DutyHistoryService.Dimension.REPLACED_ASSIGNMENT,
                0, 10, historyCaller).items()).isEmpty();
    }

    @Test
    @Order(2)
    @Transactional
    void runtimePrincipalPersistsAuditOutboxAndDeliveryAndCannotMutateAuditRows() {
        String correlationId = "mysql-it-" + UUID.randomUUID();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        assertThat(auditEvents.append(null, "SYSTEM", "INTEGRATION_TEST", "IntegrationTest", null,
                now, "transactional integration probe", correlationId, null, null,
                "integration-test", now)).isEqualTo(1);
        assertThat(auditEvents.findByCorrelationId(correlationId)).isPresent();

        String eventKey = "mysql-it-" + UUID.randomUUID();
        assertThat(outbox.append(eventKey, "INTEGRATION_TEST", "IntegrationTest", 1L,
                null, null, null, "integration-test", "non-sensitive test payload",
                "PENDING", (short) 0, null, now, now)).isEqualTo(1);
        var notification = outbox.findByEventKey(eventKey).orElseThrow();

        assertThat(deliveries.append(notification.getId(), "IN_APP", (short) 1, "SENT",
                null, now, null, null, now)).isEqualTo(1);
        assertThat(deliveries.findByNotificationOutbox_IdOrderByAttemptNumberAsc(notification.getId()))
                .singleElement()
                .satisfies(delivery -> {
                    assertThat(delivery.getChannelCode()).isEqualTo("IN_APP");
                    assertThat(delivery.getDeliveryStatus()).isEqualTo("SENT");
                });

        String grants = String.join(" ", jdbc.queryForList("SHOW GRANTS FOR CURRENT_USER()", String.class))
                .toUpperCase();
        assertThat(grants).contains("SELECT", "INSERT")
                .contains("UPDATE")
                .doesNotContain("DELETE", "ALL PRIVILEGES");
        assertThat(tablePrivilegeCount("audit_event", "UPDATE")).isZero();
        assertThat(tablePrivilegeCount("notification_delivery", "UPDATE")).isZero();
        assertThat(tablePrivilegeCount("employee", "UPDATE")).isEqualTo(1);

        assertThrows(org.springframework.dao.DataAccessException.class,
                () -> jdbc.update("UPDATE audit_event SET reason = reason WHERE correlation_id = ?", correlationId));
        assertThrows(org.springframework.dao.DataAccessException.class,
                () -> jdbc.update("DELETE FROM audit_event WHERE correlation_id = ?", correlationId));
    }

    @Test
    @Order(3)
    @Transactional
    void mysqlEnforcesCheckConstraintsAndDeferredAccountForeignKeys() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        assertThrows(org.springframework.dao.DataAccessException.class, () -> jdbc.update("""
                INSERT INTO audit_event (actor_type, action_code, target_type, occurred_at_utc,
                    source_module, created_at_utc)
                VALUES ('INVALID', 'TEST', 'IntegrationTest', ?, 'integration-test', ?)
                """, now, now));

        assertThrows(org.springframework.dao.DataAccessException.class, () -> jdbc.update("""
                INSERT INTO notification_outbox (event_key, event_type, aggregate_type, aggregate_id,
                    template_code, delivery_status, attempt_count, created_at_utc, updated_at_utc)
                VALUES (?, 'TEST', 'IntegrationTest', 1, 'integration-test', 'INVALID', 0, ?, ?)
                """, "mysql-invalid-" + UUID.randomUUID(), now, now));

        String suffix = UUID.randomUUID().toString();
        long employeeId = insertEmployee("AV-" + suffix.substring(0, 8), "Availability",
                suffix + "@example.test", now);
        long availabilityId = insertAndGetId("""
                INSERT INTO availability_record (employee_id, availability_type, start_date, end_date,
                    recorded_at_utc, status, created_at_utc, updated_at_utc)
                VALUES (?, 'UNAVAILABLE', ?, ?, ?, 'PENDING', ?, ?)
                """, employeeId, now.toLocalDate(), now.toLocalDate(), now, now, now);
        assertThat(jdbc.update("UPDATE availability_record SET status = 'APPROVED' WHERE id = ?", availabilityId))
                .isEqualTo(1);
        assertThat(jdbc.update("UPDATE availability_record SET status = 'REJECTED' WHERE id = ?", availabilityId))
                .isEqualTo(1);
        assertThrows(org.springframework.dao.DataAccessException.class, () -> jdbc.update(
                "UPDATE availability_record SET status = 'INVALID' WHERE id = ?", availabilityId));

        assertConstraintExists("notification_outbox", "fk_notification_outbox_recipient_user_account");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE() AND table_name = 'notification_outbox'
                  AND column_name = 'recipient_user_account_id'
                  AND referenced_table_name = 'user_account'
                  AND referenced_column_name = 'id'
                """, Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT @@SESSION.FOREIGN_KEY_CHECKS", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT @@GLOBAL.FOREIGN_KEY_CHECKS", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT engine FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'notification_outbox'
                """, String.class)).isEqualToIgnoringCase("InnoDB");
        assertThat(jdbc.queryForObject("""
                SELECT constraint_type FROM information_schema.table_constraints
                WHERE table_schema = DATABASE() AND table_name = 'notification_outbox'
                  AND constraint_name = 'fk_notification_outbox_recipient_user_account'
                """, String.class)).isEqualTo("FOREIGN KEY");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_account WHERE id = 999999999", Integer.class))
                .isZero();
        assertThrows(SQLException.class, () -> {
            try (Connection root = DriverManager.getConnection(MYSQL.getJdbcUrl(), "root", MYSQL.getPassword());
                 Statement statement = root.createStatement()) {
                statement.execute("SET FOREIGN_KEY_CHECKS = 1");
                statement.execute("INSERT INTO notification_outbox (event_key,event_type,aggregate_type,aggregate_id,recipient_user_account_id,template_code,delivery_status,attempt_count,created_at_utc,updated_at_utc) VALUES ('root-invalid-fk-probe','TEST','IntegrationTest',1,999999999,'probe','PENDING',0,NOW(6),NOW(6))");
            }
        });
        assertThrows(org.springframework.dao.DataAccessException.class, () -> jdbc.update("""
                INSERT INTO notification_outbox (event_key, event_type, aggregate_type, aggregate_id,
                    recipient_user_account_id, template_code, delivery_status, attempt_count,
                    created_at_utc, updated_at_utc)
                VALUES (?, 'TEST', 'IntegrationTest', 1, 999999999, 'integration-test',
                    'PENDING', 0, ?, ?)
                """, "mysql-runtime-invalid-fk-" + UUID.randomUUID(), now, now));

        LocalDate today = now.toLocalDate();
        String email = "unique-" + UUID.randomUUID() + "@example.test";
        String employeeCode = "U" + UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("""
                INSERT INTO employee (employee_code,first_name,last_name,work_email,employment_start_date,
                    status,created_at_utc,updated_at_utc,row_version)
                VALUES (?, 'Unique', 'Probe', ?, ?, 'ACTIVE', ?, ?, 0)
                """, employeeCode, email, today, now, now);
        assertThrows(org.springframework.dao.DataAccessException.class, () -> jdbc.update("""
                INSERT INTO employee (employee_code,first_name,last_name,work_email,employment_start_date,
                    status,created_at_utc,updated_at_utc,row_version)
                VALUES (?, 'Duplicate', 'Probe', ?, ?, 'ACTIVE', ?, ?, 0)
                """, "D" + UUID.randomUUID().toString().substring(0, 8), email, today, now, now));
    }

    @Test
    @Order(4)
    @Transactional
    void mysqlPersistsEmployeeTeamAndVersionedTeamLeadWithActorAudit() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        var today = now.toLocalDate();
        String suffix = UUID.randomUUID().toString();
        Employee employee = employees.save(new Employee("IT-" + suffix.substring(0, 8), "Integration", "Member",
                suffix + "@example.test", today.minusDays(30), null, today, null, now.toInstant(ZoneOffset.UTC)));
        Team team = teams.save(new Team("IT-" + suffix.substring(0, 8), "Integration Team", today,
                now.toInstant(ZoneOffset.UTC)));
        var accountKey = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO user_account (employee_id, username, email, password_hash, account_status,
                        failed_login_count, created_at_utc, updated_at_utc)
                    VALUES (?, ?, ?, 'integration-test-hash', 'PENDING', 0, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, employee.getId());
            statement.setString(2, "it-" + suffix);
            statement.setString(3, suffix + "-account@example.test");
            statement.setObject(4, now);
            statement.setObject(5, now);
            return statement;
        }, accountKey);
        Long accountId = accountKey.getKey().longValue();

        TeamLeadAssignment assignment = teamLeads.save(new TeamLeadAssignment(
                team.getId(), employee.getId(), today, null, accountId, now.toInstant(ZoneOffset.UTC)));
        entityManager.flush();
        assertThat(assignment.getRowVersion()).isZero();
        assertThat(teamLeads.findById(assignment.getId())).isPresent();

        String correlationId = "mysql-lead-it-" + suffix;
        assertThat(auditEvents.append(accountId, "USER", "TEAM_LEAD_APPOINTED", "TeamLeadAssignment",
                assignment.getId(), now, "integration test", correlationId, null, "created",
                "organization", now)).isEqualTo(1);
        assignment.closeOn(today.plusDays(20));
        teamLeads.save(assignment);
        entityManager.flush();
        assertThat(assignment.getRowVersion()).isEqualTo(1L);
        assertThat(auditEvents.findByCorrelationId(correlationId)).isPresent()
                .get().extracting(event -> event.getActorUserAccountId()).isEqualTo(accountId);

        var administrator = UsernamePasswordAuthenticationToken.authenticated("it-" + suffix, "", Arrays.asList(
                new SimpleGrantedAuthority("ROLE_ADMIN"),
                new SimpleGrantedAuthority("ORG.TEAM_LEAD.MANAGE"),
                new SimpleGrantedAuthority("SCOPE:ORG")));
        assertThrows(OrganizationService.OrganizationValidationException.class,
                () -> organizationService.appointTeamLead(team.getId(), "\"0\"", employee.getId(),
                        today.plusDays(10), administrator));
        assertThat(teamLeads.findByTeamIdOrderByValidFromDesc(team.getId())).hasSize(1);
    }

    @Test
    @Order(5)
    @Transactional
    void approvedReplacementPublishesAChildVersionAndTransfersPrimaryCredit() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDate holidayDate = LocalDate.of(2030, 12, 25);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        long requesterEmployee = insertEmployee("R-" + suffix.substring(0, 8), "Requester", suffix + "a@example.test", now);
        long standbyEmployee = insertEmployee("S-" + suffix.substring(0, 8), "Standby", suffix + "b@example.test", now);
        long replacementEmployee = insertEmployee("C-" + suffix.substring(0, 8), "Candidate", suffix + "c@example.test", now);
        long approverEmployee = insertEmployee("A-" + suffix.substring(0, 8), "Approver", suffix + "d@example.test", now);
        long requesterAccount = insertAccount(requesterEmployee, "requester-" + suffix, suffix + "a@example.test", now);
        long approverAccount = insertAccount(approverEmployee, "approver-" + suffix, suffix + "d@example.test", now);
        long holidayId = insertAndGetId("""
                INSERT INTO holiday (holiday_name, holiday_date, primary_count, standby_count, status,
                    created_at_utc, updated_at_utc, row_version)
                VALUES ('Integration Holiday', ?, 1, 1, 'ACTIVE', ?, ?, 0)
                """, holidayDate, now, now);
        long periodId = insertAndGetId("""
                INSERT INTO roster_period (period_code, period_name, start_date, end_date, period_status,
                    created_at_utc, updated_at_utc, row_version)
                VALUES (?, 'Replacement Test', ?, ?, 'PUBLISHED', ?, ?, 0)
                """, "RP-" + suffix, holidayDate, holidayDate, now, now);
        long versionId = insertAndGetId("""
                INSERT INTO roster_version (roster_period_id, version_number, version_status,
                    created_by_user_account_id, published_by_user_account_id, published_at_utc,
                    created_at_utc, updated_at_utc, row_version)
                VALUES (?, 1, 'PUBLISHED', ?, ?, ?, ?, ?, 0)
                """, periodId, requesterAccount, approverAccount, now, now, now);
        jdbc.update("""
                INSERT INTO roster_holiday_requirement_snapshot
                    (roster_version_id, holiday_id, holiday_date_snapshot, holiday_name_snapshot,
                     primary_count, standby_count, snapshot_at_utc)
                VALUES (?, ?, ?, 'Integration Holiday', 1, 1, ?)
                """, versionId, holidayId, holidayDate, now);
        long primarySlotId = insertAndGetId("""
                INSERT INTO roster_slot (roster_version_id, holiday_id, slot_type, slot_number, created_at_utc)
                VALUES (?, ?, 'PRIMARY', 1, ?)
                """, versionId, holidayId, now);
        long standbySlotId = insertAndGetId("""
                INSERT INTO roster_slot (roster_version_id, holiday_id, slot_type, slot_number, created_at_utc)
                VALUES (?, ?, 'STANDBY', 1, ?)
                """, versionId, holidayId, now);
        long primaryAssignmentId = insertAndGetId("""
                INSERT INTO assignment (roster_slot_id, roster_version_id, holiday_id, employee_id,
                    assignment_origin, assignment_status, assigned_by_user_account_id,
                    created_at_utc, updated_at_utc)
                VALUES (?, ?, ?, ?, 'MANUAL', 'PUBLISHED', ?, ?, ?)
                """, primarySlotId, versionId, holidayId, requesterEmployee, requesterAccount, now, now);
        insertAndGetId("""
                INSERT INTO assignment (roster_slot_id, roster_version_id, holiday_id, employee_id,
                    assignment_origin, assignment_status, assigned_by_user_account_id,
                    created_at_utc, updated_at_utc)
                VALUES (?, ?, ?, ?, 'MANUAL', 'PUBLISHED', ?, ?, ?)
                """, standbySlotId, versionId, holidayId, standbyEmployee, approverAccount, now, now);
        jdbc.update("""
                INSERT INTO approval_authority_grant (user_account_id, authority_code, scope_type, team_id,
                    valid_from, valid_to, granted_by_user_account_id, reason, created_at_utc)
                VALUES (?, 'REPLACEMENT.APPROVE', 'ORGANISATION', NULL, ?, ?, ?, 'integration test grant', ?)
                """, approverAccount, holidayDate.minusYears(1), holidayDate.plusYears(1),
                requesterAccount, now);

        var requester = new UsernamePasswordAuthenticationToken("requester-" + suffix, "n/a", List.of(
                new SimpleGrantedAuthority("SCOPE:OWN:" + requesterEmployee),
                new SimpleGrantedAuthority("REPLACEMENT.REQUEST_OWN")));
        var approver = new UsernamePasswordAuthenticationToken("approver-" + suffix, "n/a", List.of(
                new SimpleGrantedAuthority("ROLE_MANAGER"),
                new SimpleGrantedAuthority("SCOPE:OWN:" + approverEmployee),
                new SimpleGrantedAuthority("REPLACEMENT.APPROVE")));
        var request = replacementService.create(primaryAssignmentId, "Unavailable on this date",
                "request-" + suffix, requester);
        assertThat(request.status()).isEqualTo("AWAITING_MANAGER_DECISION");

        var selected = replacementService.candidates(request.id(), 0, 25, approver).getContent().stream()
                .filter(candidate -> candidate.employeeId().equals(replacementEmployee))
                .findFirst().orElseThrow();
        assertThat(selected.eligible()).isTrue();
        assertThat(selected.available()).isTrue();

        var result = replacementService.decide(request.id(), new ReplacementService.DecisionInput(
                com.holidayroster.replacement.domain.ReplacementDecision.Value.APPROVED,
                replacementEmployee, "Approved after eligibility review"), "\"0\"", "decision-" + suffix, approver);

        assertThat(result.status()).isEqualTo("APPROVED");
        assertThat(result.selectedReplacementEmployeeId()).isEqualTo(replacementEmployee);
        assertThat(result.decisions()).singleElement().satisfies(decision -> {
            assertThat(decision.decision()).isEqualTo("APPROVED");
            assertThat(decision.approverUserAccountId()).isEqualTo(approverAccount);
        });
        assertThat(jdbc.queryForObject("SELECT version_status FROM roster_version WHERE id = ?",
                String.class, versionId)).isEqualTo("SUPERSEDED");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM assignment a
                JOIN roster_version v ON v.id = a.roster_version_id
                JOIN roster_slot s ON s.id = a.roster_slot_id
                WHERE v.version_status = 'PUBLISHED' AND s.slot_type = 'PRIMARY'
                  AND a.employee_id = ?
                """, Integer.class, replacementEmployee)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT employee_id FROM assignment WHERE id = ?",
                Long.class, primaryAssignmentId)).isEqualTo(requesterEmployee);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM assignment_change WHERE replacement_request_id = ?",
                Integer.class, request.id())).isEqualTo(1);
    }

    @Test
    @Order(6)
    void loginThrottleAppliesProgressiveAccountAndIpLimitsAndExpiresWindows() {
        Instant start = Instant.parse("2031-01-01T00:00:00Z");
        String identity = "throttle-" + UUID.randomUUID();
        String ip = "192.0.2.41";

        loginThrottle.acquire(identity, ip, start);
        loginThrottle.failed(identity, ip, start);
        assertThrows(LoginThrottleService.LoginThrottledException.class,
                () -> loginThrottle.acquire(identity, ip, start.plusMillis(249)));
        loginThrottle.acquire(identity, ip, start.plusMillis(250));
        loginThrottle.failed(identity, ip, start.plusMillis(250));
        assertThrows(LoginThrottleService.LoginThrottledException.class,
                () -> loginThrottle.acquire(identity, ip, start.plusMillis(749)));
        loginThrottle.acquire(identity, ip, start.plusMillis(750));
        loginThrottle.succeeded(identity, ip, start.plusMillis(750));
        loginThrottle.acquire(identity, ip, start.plusMillis(751));

        String sharedIp = "192.0.2.42";
        for (int attempt = 0; attempt < 5; attempt++) {
            loginThrottle.acquire("different-user-" + UUID.randomUUID(), sharedIp, start);
        }
        assertThrows(LoginThrottleService.LoginThrottledException.class,
                () -> loginThrottle.acquire("sixth-user-" + UUID.randomUUID(), sharedIp, start));
        loginThrottle.acquire("window-expired-user-" + UUID.randomUUID(), sharedIp,
                start.plus(Duration.ofMinutes(5)));
    }

    @Test
    @Order(7)
    void accountThrottleFollowsAnAccountAcrossLoginNamesAndIpAddresses() {
        LocalDateTime created = LocalDateTime.of(2031, 1, 1, 0, 0);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        long employeeId = insertEmployee("T-" + suffix.substring(0, 8), "Throttle",
                suffix + "@example.test", created);
        String username = "throttle-account-" + suffix;
        String email = suffix + "@example.test";
        insertAccount(employeeId, username, email, created);
        Instant start = Instant.parse("2031-01-01T00:00:00Z");

        loginThrottle.acquire(username, "198.51.100.1", start);
        loginThrottle.failed(username, "198.51.100.1", start);
        assertThrows(LoginThrottleService.LoginThrottledException.class,
                () -> loginThrottle.acquire(email, "198.51.100.2", start.plusMillis(100)));
        loginThrottle.succeeded(email, "198.51.100.3", start.plusMillis(250));
        loginThrottle.acquire(username, "198.51.100.4", start.plusMillis(251));

        for (int failure = 1; failure <= 10; failure++) {
            loginThrottle.failed(username, "198.51.100." + (failure + 10),
                    start.plusSeconds(failure * 2L));
        }
        assertThrows(LoginThrottleService.LoginThrottledException.class,
                () -> loginThrottle.acquire(email, "198.51.100.40", start.plusSeconds(30)));
        loginThrottle.recovered(username, start.plusSeconds(31));
        loginThrottle.acquire(email, "198.51.100.41", start.plusSeconds(31));
    }

    @Test
    @Order(8)
    void concurrentFailedLoginsShareTheAccountThrottleAcrossWorkers() throws Exception {
        Instant start = Instant.parse("2032-01-01T00:00:00Z");
        String identity = "concurrent-throttle-" + UUID.randomUUID();
        var executor = Executors.newFixedThreadPool(8);
        try {
            var tasks = java.util.stream.IntStream.range(0, 16)
                    .<java.util.concurrent.Callable<Void>>mapToObj(index -> () -> {
                        loginThrottle.failed(identity, "203.0.113." + index, start);
                        return null;
                    }).toList();
            for (var future : executor.invokeAll(tasks)) future.get();
        } finally {
            executor.shutdown();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
        assertThrows(LoginThrottleService.LoginThrottledException.class,
                () -> loginThrottle.acquire(identity, "203.0.113.99", start.plusSeconds(30)));
    }

    @Test
    @Order(9)
    @Transactional
    void freshMigrationsProvisionCanonicalMemberRoleAndLeastPrivilegePermissions() {
        LocalDateTime created = LocalDateTime.of(2033, 1, 1, 0, 0);
        LocalDate today = created.toLocalDate();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        long adminEmployeeId = insertEmployee("M-" + suffix.substring(0, 8), "Admin",
                suffix + "a@example.test", created);
        String adminUsername = "seed-admin-" + suffix;
        long adminAccountId = insertAccount(adminEmployeeId, adminUsername,
                suffix + "a-account@example.test", created);
        assignRole(adminAccountId, adminAccountId, "ADMIN", today, created);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM app_role WHERE role_code = 'EMPLOYEE'",
                Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM app_role", Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM role_permission rp
                LEFT JOIN app_role r ON r.id = rp.role_id
                WHERE r.id IS NULL
                """, Integer.class)).isZero();

        var administrator = new UsernamePasswordAuthenticationToken(adminUsername, "n/a", List.of(
                new SimpleGrantedAuthority("ROLE_ADMIN"),
                new SimpleGrantedAuthority("ORG.USER.MANAGE"),
                new SimpleGrantedAuthority("SCOPE:ORG")));
        String memberCode = "NEW-" + suffix.substring(0, 8);
        Employee createdEmployee = organizationService.createEmployee(memberCode, "New", "Member",
                suffix + "new@example.test", today, null, today, null, administrator);
        var memberAccount = userAccounts.findByEmployeeId(createdEmployee.getId()).orElseThrow();
        assertThat(jdbc.queryForObject("""
                SELECT r.role_code FROM user_role_assignment ura
                JOIN app_role r ON r.id = ura.role_id
                WHERE ura.user_account_id = ?
                """, String.class, memberAccount.getId())).isEqualTo("MEMBER");
        List<String> memberPermissions =
                accountAuthorities.effectivePermissionCodes(memberAccount.getId(), today);
        assertThat(memberPermissions).contains("HANDOVER.READ", "DUTY.REPORT.READ")
                .doesNotContain("ORG.TEAM_LEAD.MANAGE", "ORG.AUTHORITY.MANAGE");
        assertThat(memberPermissions).contains("AVAILABILITY.READ");

        List<String> administratorPermissions =
                accountAuthorities.effectivePermissionCodes(adminAccountId, today);
        assertThat(administratorPermissions).contains(
                "ORG.TEAM_LEAD.MANAGE", "ORG.AUTHORITY.MANAGE", "HANDOVER.READ");
        assertThat(administratorPermissions).doesNotContain("STANDBY.ACTIVATE");
        var resolvedAdmin = new UsernamePasswordAuthenticationToken(adminUsername, "n/a",
                java.util.stream.Stream.concat(
                        administratorPermissions.stream().map(SimpleGrantedAuthority::new),
                        java.util.stream.Stream.of(new SimpleGrantedAuthority("ROLE_ADMIN"),
                                new SimpleGrantedAuthority("SCOPE:ORG"))).toList());
        assertThat(authorization.hasOrganizationPermission(
                resolvedAdmin, "ORG.TEAM_LEAD.MANAGE", true)).isTrue();
        assertThat(authorization.hasOrganizationPermission(
                resolvedAdmin, "ORG.AUTHORITY.MANAGE", true)).isTrue();

        long leadEmployeeId = insertEmployee("L-" + suffix.substring(0, 8), "Lead",
                suffix + "l@example.test", created);
        long leadAccountId = insertAccount(leadEmployeeId, "seed-lead-" + suffix,
                suffix + "l-account@example.test", created);
        assignRole(leadAccountId, adminAccountId, "TEAM_LEAD", today, created);
        List<String> leadPermissions = accountAuthorities.effectivePermissionCodes(leadAccountId, today);
        var resolvedLead = new UsernamePasswordAuthenticationToken("seed-lead-" + suffix, "n/a",
                java.util.stream.Stream.concat(
                        leadPermissions.stream().map(SimpleGrantedAuthority::new),
                        java.util.stream.Stream.of(new SimpleGrantedAuthority("ROLE_TEAM_LEAD"),
                                new SimpleGrantedAuthority("SCOPE:ORG"))).toList());
        assertThat(leadPermissions).contains("HANDOVER.READ")
                .doesNotContain("ORG.TEAM_LEAD.MANAGE", "ORG.AUTHORITY.MANAGE");
        assertThat(authorization.hasOrganizationPermission(
                resolvedLead, "ORG.TEAM_LEAD.MANAGE", true)).isFalse();

        long managerEmployeeId = insertEmployee("G-" + suffix.substring(0, 8), "Manager",
                suffix + "g@example.test", created);
        long managerAccountId = insertAccount(managerEmployeeId, "seed-manager-" + suffix,
                suffix + "g-account@example.test", created);
        assignRole(managerAccountId, adminAccountId, "MANAGER", today, created);
        List<String> managerPermissions = accountAuthorities.effectivePermissionCodes(managerAccountId, today);
        assertThat(managerPermissions).contains(
                "ORG.USER.READ", "REPLACEMENT.APPROVE", "HANDOVER.READ", "AVAILABILITY.READ");
    }

    @Test
    @Order(10)
    void passwordResetThrottleIsPersistentBoundedAndWindowed() {
        Instant start = Instant.parse("2034-01-01T00:00:00Z");
        String email = "reset-" + UUID.randomUUID() + "@example.test";
        assertThat(loginThrottle.passwordResetAttempt(email, "198.51.100.1", start))
                .isEqualTo(LoginThrottleService.PasswordResetDecision.ALLOWED);
        assertThat(loginThrottle.passwordResetAttempt(email, "198.51.100.2", start))
                .isEqualTo(LoginThrottleService.PasswordResetDecision.ALLOWED);
        assertThat(loginThrottle.passwordResetAttempt(email, "198.51.100.3", start))
                .isEqualTo(LoginThrottleService.PasswordResetDecision.EMAIL_SUPPRESSED);
        assertThat(loginThrottle.passwordResetAttempt(
                "unknown-" + UUID.randomUUID() + "@example.test", "198.51.100.4", start))
                .isEqualTo(LoginThrottleService.PasswordResetDecision.ALLOWED);

        String sharedIp = "203.0.113.91";
        for (int attempt = 0; attempt < 10; attempt++) {
            assertThat(loginThrottle.passwordResetAttempt(
                    "ip-limit-" + UUID.randomUUID() + "@example.test", sharedIp, start))
                    .isEqualTo(LoginThrottleService.PasswordResetDecision.ALLOWED);
        }
        assertThat(loginThrottle.passwordResetAttempt(
                "another-" + UUID.randomUUID() + "@example.test", sharedIp, start))
                .isEqualTo(LoginThrottleService.PasswordResetDecision.IP_LIMITED);
        assertThat(loginThrottle.passwordResetAttempt(
                "after-window-" + UUID.randomUUID() + "@example.test", sharedIp, start.plusSeconds(301)))
                .isEqualTo(LoginThrottleService.PasswordResetDecision.ALLOWED);
    }

    @Test
    @Order(11)
    @Transactional
    void passwordResetEndpointIsNonEnumeratingAndRecoveryReopensEmailWindow() throws Exception {
        LocalDateTime created = LocalDateTime.now(ZoneOffset.UTC);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        long employeeId = insertEmployee("P-" + suffix.substring(0, 8), "Reset",
                suffix + "@example.test", created);
        String email = suffix + "@example.test";
        insertAccount(employeeId, "reset-user-" + suffix, email, created);
        assertThat(userAccounts.findByEmailIgnoreCase(email)).isPresent();
        assertThat(environment.getProperty("app.public-base-url"))
                .isEqualTo("https://roster.example.test");

        MvcResult known = resetRequest(email, "192.0.2.110");
        MvcResult unknown = resetRequest("missing-" + suffix + "@example.test", "192.0.2.111");
        assertThat(known.getResponse().getStatus()).isEqualTo(202);
        assertThat(unknown.getResponse().getStatus()).isEqualTo(202);
        assertThat(known.getResponse().getContentAsString())
                .isEqualTo(unknown.getResponse().getContentAsString()).isEmpty();

        String payload = jdbc.queryForObject("""
                SELECT payload_text FROM notification_outbox
                WHERE event_type = 'PASSWORD_RESET'
                ORDER BY id DESC LIMIT 1
                """, String.class);
        int tokenStart = payload.indexOf("?token=");
        assertThat(tokenStart).isGreaterThanOrEqualTo(0);
        String token = payload.substring(tokenStart + "?token=".length()).trim();
        assertThat(token).isNotBlank();
        accountLifecycle.resetPassword(token, "RecoveredPassword#2034");
        String passwordHash = userAccounts.findByEmailIgnoreCase(email).orElseThrow().getPasswordHash();
        assertThat(passwordHash).isNotEqualTo("unused");
        assertThat(passwordEncoder.matches("RecoveredPassword#2034", passwordHash)).isTrue();
        assertThat(loginThrottle.passwordResetAttempt(email, "192.0.2.112"))
                .isEqualTo(LoginThrottleService.PasswordResetDecision.ALLOWED);

        String limitedIp = "192.0.2.191";
        for (int attempt = 0; attempt < 10; attempt++) {
            assertThat(resetRequest("limit-" + UUID.randomUUID() + "@example.test", limitedIp)
                    .getResponse().getStatus()).isEqualTo(202);
        }
        assertThat(resetRequest("rate-limited-" + UUID.randomUUID() + "@example.test", limitedIp)
                .getResponse().getStatus()).isEqualTo(429);
    }

    @Test
    @Order(12)
    @Transactional
    void rosterRevisionChecksTheLockedSourceVersionEtagAndSupportsReplay() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDate holidayDate = LocalDate.of(2035, 12, 25);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        long employeeId = insertEmployee("V-" + suffix.substring(0, 8), "Revision",
                suffix + "@example.test", now);
        long accountId = insertAccount(employeeId, "revision-" + suffix, suffix + "@account.example.test", now);
        long holidayId = insertAndGetId("""
                INSERT INTO holiday (holiday_name, holiday_date, primary_count, standby_count, status,
                    created_at_utc, updated_at_utc, row_version)
                VALUES ('Revision Holiday', ?, 1, 0, 'ACTIVE', ?, ?, 0)
                """, holidayDate, now, now);
        long periodId = insertAndGetId("""
                INSERT INTO roster_period (period_code, period_name, start_date, end_date, period_status,
                    created_at_utc, updated_at_utc, row_version)
                VALUES (?, 'Revision ETag Test', ?, ?, 'PUBLISHED', ?, ?, 0)
                """, "ET-" + suffix, holidayDate, holidayDate, now, now);
        long sourceVersionId = insertAndGetId("""
                INSERT INTO roster_version (roster_period_id, version_number, version_status,
                    created_by_user_account_id, published_by_user_account_id, published_at_utc,
                    created_at_utc, updated_at_utc, row_version)
                VALUES (?, 1, 'PUBLISHED', ?, ?, ?, ?, ?, 0)
                """, periodId, accountId, accountId, now, now, now);
        jdbc.update("""
                INSERT INTO roster_holiday_requirement_snapshot
                    (roster_version_id, holiday_id, holiday_date_snapshot, holiday_name_snapshot,
                     primary_count, standby_count, snapshot_at_utc)
                VALUES (?, ?, ?, 'Revision Holiday', 1, 0, ?)
                """, sourceVersionId, holidayId, holidayDate, now);
        var actor = new UsernamePasswordAuthenticationToken("revision-" + suffix, "n/a", List.of(
                new SimpleGrantedAuthority("ROSTER.REVISE"), new SimpleGrantedAuthority("SCOPE:ORG")));
        var change = new com.holidayroster.roster.application.RosterService.RevisionChange(
                holidayId, com.holidayroster.roster.application.RosterService.RevisionChangeType.DATE,
                holidayDate.plusDays(1), null, null, null, null, null, null);
        jdbc.update("UPDATE roster_version SET row_version = 1 WHERE id = ?", sourceVersionId);

        assertThrows(OrganizationService.InvalidOrganizationState.class,
                () -> replacementRevision(sourceVersionId, "\"0\"", "revision-stale-" + suffix,
                        change, actor));
        var created = replacementRevision(sourceVersionId, "\"1\"", "revision-valid-" + suffix,
                change, actor);
        var replay = replacementRevision(sourceVersionId, "\"1\"", "revision-valid-" + suffix,
                change, actor);
        assertThat(created.getId()).isEqualTo(replay.getId());
        assertThat(created.getParentVersionId()).isEqualTo(sourceVersionId);

        jdbc.update("UPDATE roster_version SET row_version = 2 WHERE id = ?", sourceVersionId);
        entityManager.clear();
        assertThrows(OrganizationService.InvalidOrganizationState.class,
                () -> replacementRevision(sourceVersionId, "\"1\"", "revision-concurrent-" + suffix,
                        change, actor));
    }

    @Test
    @Order(13)
    void concurrentPasswordResetAttemptsRespectThePerEmailCap() throws Exception {
        String email = "concurrent-reset-" + UUID.randomUUID() + "@example.test";
        Instant start = Instant.parse("2036-01-01T00:00:00Z");
        var executor = Executors.newFixedThreadPool(8);
        try {
            var tasks = java.util.stream.IntStream.range(0, 12)
                    .<java.util.concurrent.Callable<LoginThrottleService.PasswordResetDecision>>mapToObj(index ->
                            () -> loginThrottle.passwordResetAttempt(email, "198.51.100." + (index + 1), start))
                    .toList();
            long allowed = executor.invokeAll(tasks).stream()
                    .map(future -> {
                        try {
                            return future.get();
                        } catch (Exception exception) {
                            throw new IllegalStateException(exception);
                        }
                    })
                    .filter(decision -> decision == LoginThrottleService.PasswordResetDecision.ALLOWED)
                    .count();
            assertThat(allowed).isEqualTo(2);
        } finally {
            executor.shutdown();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    @Order(14)
    void adminAndMemberCanAuthenticateThroughTheSessionEndpoint() throws Exception {
        Instant now = Instant.now();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDateTime nowUtc = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        String password = "IntegrationLogin#2026";
        String passwordHash = passwordEncoder.encode(password);

        for (String role : List.of("ADMIN", "MEMBER")) {
            String suffix = UUID.randomUUID().toString();
            String username = "login-" + role.toLowerCase() + "-" + suffix;
            long employeeId = insertEmployee("LG-" + suffix.substring(0, 8), "Login",
                    suffix + "@example.test", nowUtc);
            long accountId = insertAccount(employeeId, username, suffix + "-account@example.test", nowUtc);
            jdbc.update("""
                    UPDATE user_account
                    SET password_hash = ?, account_status = 'ACTIVE', password_changed_at_utc = ?
                    WHERE id = ?
                    """, passwordHash, nowUtc, accountId);
            assignRole(accountId, accountId, role, today, nowUtc);
            assertThat(authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(username, password)).isAuthenticated())
                    .isTrue();

            MvcResult result = mockMvc.perform(post("/api/v2/session/login")
                            .with(csrf())
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content("""
                                    {"username":"%s","password":"%s"}
                                    """.formatted(username, password)))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                    .andReturn();

            assertThat(result.getRequest().getSession(false)).isNotNull();
            assertThat(result.getResponse().getContentAsString()).contains("\"ROLE_" + role + "\"");
        }
    }

    @Test
    @Order(15)
    void initialAdminAndDemoMemberAccountsAuthenticateWithTheirAssignedRoles() throws Exception {
        LoginFixture initialAdmin = provisionLoginAccount("ADMIN", "initial-admin");
        LoginFixture demoMember = provisionLoginAccount("MEMBER", "demo-member");

        MvcResult adminLogin = performLogin(initialAdmin.username(), initialAdmin.password());
        assertThat(adminLogin.getResponse().getStatus()).isEqualTo(200);
        assertThat(adminLogin.getResponse().getContentAsString()).contains("\"ROLE_ADMIN\"");

        MvcResult memberLogin = performLogin(demoMember.email(), demoMember.password());
        assertThat(memberLogin.getResponse().getStatus()).isEqualTo(200);
        assertThat(memberLogin.getResponse().getContentAsString()).contains("\"ROLE_MEMBER\"");
    }

    @Test
    @Order(16)
    void invalidPasswordAndUnknownAccountReturnUnauthorized() throws Exception {
        LoginFixture account = provisionLoginAccount("MEMBER", "invalid-password");

        assertThat(performLogin(account.username(), "WrongPassword#2026").getResponse().getStatus())
                .isEqualTo(401);
        assertThat(performLogin("missing-" + UUID.randomUUID(), account.password()).getResponse().getStatus())
                .isEqualTo(401);
    }

    @Test
    @Order(17)
    void disabledAccountCannotAuthenticate() throws Exception {
        LoginFixture account = provisionLoginAccount("MEMBER", "disabled-account");
        jdbc.update("UPDATE user_account SET account_status = 'DISABLED' WHERE id = ?", account.accountId());

        assertThat(performLogin(account.username(), account.password()).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    @Order(18)
    void missingAndInvalidCsrfTokensAreRejectedForLogin() throws Exception {
        String requestBody = """
                {"username":"unused","password":"unused"}
                """;
        mockMvc.perform(post("/api/v2/session/login")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());

        mockMvc.perform(post("/api/v2/session/login")
                        .header("X-CSRF-TOKEN", "invalid-csrf-token")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    @Order(19)
    void authenticatedSessionPersistsUntilLogoutAndIsRejectedAfterward() throws Exception {
        LoginFixture account = provisionLoginAccount("ADMIN", "session-lifecycle");
        MvcResult csrfBootstrap = mockMvc.perform(get("/api/v2/session/csrf"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn();
        MockHttpSession csrfSession = (MockHttpSession) csrfBootstrap.getRequest().getSession(false);
        String csrfToken = jsonMapper.readTree(csrfBootstrap.getResponse().getContentAsString())
                .get("csrfToken").asString();

        MvcResult login = mockMvc.perform(post("/api/v2/session/login")
                        .session(csrfSession)
                        .header("X-CSRF-TOKEN", csrfToken)
                        .with(request -> {
                            request.setRemoteAddr("login-session-" + UUID.randomUUID());
                            return request;
                        })
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}
                                """.formatted(account.username(), account.password())))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn();
        MockHttpSession authenticatedSession = (MockHttpSession) login.getRequest().getSession(false);
        String authenticatedCsrf = jsonMapper.readTree(login.getResponse().getContentAsString())
                .get("csrfToken").asString();

        mockMvc.perform(get("/api/v2/session/me").session(authenticatedSession))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                        "$.user.roles[0]").value("ROLE_ADMIN"));

        mockMvc.perform(post("/api/v2/session/logout")
                        .session(authenticatedSession)
                        .header("X-CSRF-TOKEN", authenticatedCsrf))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNoContent());

        mockMvc.perform(get("/api/v2/session/me").session(authenticatedSession))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
    }

    @Test
    @Order(20)
    void roleAuthoritiesRemainEnforcedAfterLogin() throws Exception {
        LoginFixture admin = provisionLoginAccount("ADMIN", "authorization-admin");
        LoginFixture member = provisionLoginAccount("MEMBER", "authorization-member");
        MockHttpSession adminSession = authenticatedSession(admin);
        MockHttpSession memberSession = authenticatedSession(member);

        mockMvc.perform(get("/api/v2/employees").session(adminSession))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        mockMvc.perform(get("/api/v2/employees").session(memberSession))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
    }

    private LoginFixture provisionLoginAccount(String role, String label) {
        Instant now = Instant.now();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDateTime nowUtc = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        String suffix = UUID.randomUUID().toString();
        String username = label + "-" + suffix;
        String email = suffix + "@example.test";
        String password = "IntegrationLogin#2026";
        long employeeId = insertEmployee("LG-" + suffix.substring(0, 8), "Login", email, nowUtc);
        long accountId = insertAccount(employeeId, username, email, nowUtc);
        jdbc.update("""
                UPDATE user_account
                SET password_hash = ?, account_status = 'ACTIVE', password_changed_at_utc = ?
                WHERE id = ?
                """, passwordEncoder.encode(password), nowUtc, accountId);
        assignRole(accountId, accountId, role, today, nowUtc);
        return new LoginFixture(accountId, username, email, password);
    }

    private MvcResult performLogin(String username, String password) throws Exception {
        return mockMvc.perform(post("/api/v2/session/login")
                        .with(csrf())
                        .with(request -> {
                            request.setRemoteAddr("login-test-" + UUID.randomUUID());
                            return request;
                        })
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}
                                """.formatted(username, password)))
                .andReturn();
    }

    private MockHttpSession authenticatedSession(LoginFixture account) throws Exception {
        MvcResult result = performLogin(account.username(), account.password());
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private record LoginFixture(long accountId, String username, String email, String password) { }

    private MvcResult resetRequest(String email, String remoteAddress) throws Exception {
        return mockMvc.perform(post("/api/v2/password-reset-requests")
                        .with(csrf())
                        .with(request -> {
                            request.setRemoteAddr(remoteAddress);
                            return request;
                        })
                        .contentType("application/json")
                        .content("{\"email\":\"" + email + "\"}"))
                .andReturn();
    }

    private com.holidayroster.roster.domain.RosterVersion replacementRevision(
            long sourceVersionId, String ifMatch, String idempotencyKey,
            com.holidayroster.roster.application.RosterService.RevisionChange change,
            org.springframework.security.core.Authentication actor) {
        return rosterService.createRevision(sourceVersionId, ifMatch, idempotencyKey,
                "Concurrent revision test", List.of(change), actor);
    }

    private void assignRole(long accountId, long assignedByAccountId, String roleCode,
            LocalDate validFrom, LocalDateTime createdAt) {
        jdbc.update("""
                INSERT INTO user_role_assignment
                    (user_account_id, role_id, valid_from, valid_to,
                     assigned_by_user_account_id, reason, created_at_utc)
                SELECT ?, id, ?, NULL, ?, 'Integration role seed check', ?
                FROM app_role WHERE role_code = ?
                """, accountId, validFrom, assignedByAccountId, createdAt, roleCode);
    }

    private long insertEmployee(String code, String firstName, String email, LocalDateTime now) {
        return insertAndGetId("""
                INSERT INTO employee (employee_code, first_name, last_name, work_email,
                    employment_start_date, rotation_eligible_from, status, created_at_utc,
                    updated_at_utc, row_version)
                VALUES (?, ?, 'Tester', ?, ?, ?, 'ACTIVE', ?, ?, 0)
                """, code, firstName, email, LocalDate.of(2020, 1, 1), LocalDate.of(2020, 1, 1), now, now);
    }

    private long insertAccount(long employeeId, String username, String email, LocalDateTime now) {
        return insertAndGetId("""
                INSERT INTO user_account (employee_id, username, email, password_hash, account_status,
                    created_at_utc, updated_at_utc)
                VALUES (?, ?, ?, 'unused', 'ACTIVE', ?, ?)
                """, employeeId, username, email, now, now);
    }

    private long insertAndGetId(String sql, Object... arguments) {
        jdbc.update(sql, arguments);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void assertTableExists(String table) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = ?
                """, Integer.class, table);
        assertThat(count).isEqualTo(1);
    }

    private void assertIndexExists(String table, String index) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = ? AND index_name = ?
                """, Integer.class, table, index);
        assertThat(count).isGreaterThan(0);
    }

    private void assertConstraintExists(String table, String constraint) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.table_constraints
                WHERE table_schema = DATABASE() AND table_name = ? AND constraint_name = ?
                """, Integer.class, table, constraint);
        assertThat(count).isEqualTo(1);
    }

    private int userAccountReferenceCount() {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE()
                    AND table_name IN ('audit_event', 'notification_outbox')
                    AND referenced_table_name = 'user_account'
                """, Integer.class);
        return count == null ? 0 : count;
    }

    private int teamLeadAccountReferenceCount() {
        return referenceCount("team_lead_assignment", "user_account");
    }

    private int referenceCount(String table, String referencedTable) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE() AND table_name = ?
                    AND referenced_table_name = ?
                """, Integer.class, table, referencedTable);
        return count == null ? 0 : count;
    }

    private boolean columnIsNullable(String table, String column) {
        String nullable = jdbc.queryForObject("""
                SELECT IS_NULLABLE FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?
                """, String.class, table, column);
        return "YES".equalsIgnoreCase(nullable);
    }

    private int tablePrivilegeCount(String table, String privilege) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.table_privileges
                WHERE table_schema = DATABASE() AND table_name = ?
                    AND privilege_type = ? AND grantee LIKE '%roster_app%'
                """, Integer.class, table, privilege);
        return count == null ? 0 : count;
    }

    private int columnLength(String table, String column) {
        Integer length = jdbc.queryForObject("""
                SELECT CHARACTER_MAXIMUM_LENGTH FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?
                """, Integer.class, table, column);
        return length == null ? 0 : length;
    }

    private boolean columnExists(String table, String column) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?
                """, Integer.class, table, column);
        return count != null && count == 1;
    }

    private static String randomSecret() {
        return UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
    }
}
