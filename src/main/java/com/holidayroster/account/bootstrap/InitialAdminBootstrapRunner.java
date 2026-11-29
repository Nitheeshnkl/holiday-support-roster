package com.holidayroster.account.bootstrap;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.UUID;

/**
 * One-time initial administrator bootstrap runner.
 * <p>
 * Strictly constrained to the 'local' Spring profile.
 * Executes if and only if no user accounts exist in the target database.
 * Never resets or modifies existing accounts.
 * Reads credentials from environment variables without logging passwords or hashes.
 */
@Component
@Profile("local")
@Order(100)
public class InitialAdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitialAdminBootstrapRunner.class);

    private final UserAccountRepository accounts;
    private final EmployeeRepository employees;
    private final BCryptPasswordEncoder passwordEncoder;
    private final AuditEventRepository auditEvents;
    private final EntityManager entityManager;
    private final Clock clock;

    @Value("${app.bootstrap.admin.enabled:false}")
    private boolean enabled;

    @Value("${app.bootstrap.admin.username:}")
    private String adminUsername;

    @Value("${app.bootstrap.admin.email:}")
    private String adminEmail;

    @Value("${app.bootstrap.admin.password:}")
    private String adminPassword;

    @Value("${app.bootstrap.admin.name:}")
    private String adminName;

    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    public InitialAdminBootstrapRunner(
            UserAccountRepository accounts,
            EmployeeRepository employees,
            BCryptPasswordEncoder passwordEncoder,
            AuditEventRepository auditEvents,
            EntityManager entityManager,
            Clock clock) {
        this.accounts = accounts;
        this.employees = employees;
        this.passwordEncoder = passwordEncoder;
        this.auditEvents = auditEvents;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled) {
            log.debug("Initial administrator bootstrap runner is disabled.");
            return;
        }

        // Safety verification: confirm database target is local development database on loopback interface
        boolean isLocalHost = datasourceUrl != null && (datasourceUrl.contains("127.0.0.1") || datasourceUrl.contains("localhost"));
        boolean isDevDatabase = datasourceUrl != null && datasourceUrl.contains("holiday_roster_dev");
        if (!isLocalHost || !isDevDatabase) {
            log.warn("Initial administrator bootstrap aborted: target database URL must be a local development database (127.0.0.1 or localhost / holiday_roster_dev).");
            return;
        }

        // Guard: only execute when no user accounts exist
        long accountCount = accounts.count();
        if (accountCount > 0) {
            log.info("Initial administrator bootstrap skipped: {} user accounts already present in database.", accountCount);
            return;
        }

        // Validate presence of required environment configuration
        if (adminUsername == null || adminUsername.isBlank()
                || adminEmail == null || adminEmail.isBlank()
                || adminPassword == null || adminPassword.isBlank()) {
            log.info("Initial administrator bootstrap: credentials not supplied via environment (INITIAL_ADMIN_*). Skipping.");
            return;
        }

        String username = adminUsername.trim();
        String email = adminEmail.trim().toLowerCase(Locale.ROOT);

        // Validate password against confirmed policy (>=12 chars, <=72 UTF-8 bytes)
        int characters = adminPassword.codePointCount(0, adminPassword.length());
        int bytes = adminPassword.getBytes(StandardCharsets.UTF_8).length;
        if (characters < 12 || bytes > 72) {
            throw new IllegalArgumentException(
                    "INITIAL_ADMIN_PASSWORD violates password policy: must be between 12 characters and 72 UTF-8 bytes.");
        }

        // Parse employee name
        String firstName = "Administrator";
        String lastName = "User";
        if (adminName != null && !adminName.isBlank()) {
            String[] parts = adminName.trim().split("\\s+", 2);
            firstName = parts[0];
            if (parts.length > 1 && !parts[1].isBlank()) {
                lastName = parts[1];
            }
        }

        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);

        // 1. Create and persist initial Employee record
        Employee employee = new Employee(
                "ADMIN01",
                firstName,
                lastName,
                email,
                today,
                null,
                today,
                null,
                now
        );
        Employee savedEmployee = employees.save(employee);

        // 2. Hash password with BCrypt cost 12 and create active UserAccount
        String passwordHash = passwordEncoder.encode(adminPassword);
        UserAccount account = new UserAccount(
                savedEmployee.getId(),
                username,
                email,
                passwordHash,
                now
        );
        account.activate(passwordHash, now);
        UserAccount savedAccount = accounts.save(account);

        // 3. Assign ADMIN role
        LocalDateTime nowUtc = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        int roleInserted = entityManager.createNativeQuery("""
                INSERT INTO user_role_assignment
                    (user_account_id, role_id, valid_from, valid_to,
                     assigned_by_user_account_id, reason, created_at_utc)
                SELECT :accountId, r.id, :validFrom, NULL, :actorId,
                       'Initial bootstrap administrator', :createdAt
                FROM app_role r WHERE r.role_code = 'ADMIN'
                """)
                .setParameter("accountId", savedAccount.getId())
                .setParameter("validFrom", today)
                .setParameter("actorId", savedAccount.getId())
                .setParameter("createdAt", nowUtc)
                .executeUpdate();

        if (roleInserted != 1) {
            throw new IllegalStateException(
                    "Initial administrator bootstrap failed: ADMIN role code was not found in app_role catalogue.");
        }

        // 4. Record audit event
        auditEvents.append(
                savedAccount.getId(),
                "SYSTEM",
                "ADMIN_BOOTSTRAP",
                "USER_ACCOUNT",
                savedAccount.getId(),
                nowUtc,
                "Initial administrator bootstrap completed",
                UUID.randomUUID().toString(),
                null,
                "username=" + savedAccount.getUsername() + ";employeeId=" + savedEmployee.getId(),
                "BOOTSTRAP",
                nowUtc
        );

        log.info("Initial administrator bootstrap completed successfully: username={}, employeeId={}, role=ADMIN.",
                savedAccount.getUsername(), savedEmployee.getId());
    }
}
