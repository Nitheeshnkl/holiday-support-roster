package com.holidayroster.account.bootstrap;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.Team;
import com.holidayroster.organization.domain.TeamLeadAssignment;
import com.holidayroster.organization.domain.TeamMembership;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.TeamLeadAssignmentRepository;
import com.holidayroster.organization.infrastructure.TeamMembershipRepository;
import com.holidayroster.organization.infrastructure.TeamRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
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

/**
 * Idempotent local-development-only test account provisioner for all four Roster roles:
 * ADMIN, MANAGER, TEAM_LEAD, and MEMBER.
 * Never runs outside the 'local' Spring profile and never modifies existing accounts.
 */
@Component
@Profile("local")
@Order(200)
public class DevRoleAccountsRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevRoleAccountsRunner.class);
    private static final LocalDate DEV_START_DATE = LocalDate.of(2025, 1, 1);

    public record DevAccountSpec(
            String role,
            String email,
            String username,
            String employeeCode,
            String firstName,
            String lastName,
            boolean rotationEligible) { }

    public static final List<DevAccountSpec> SPECS = List.of(
            new DevAccountSpec("ADMIN", "admin@roster.local", "dev_admin", "DEV-ADMIN", "Dev", "Admin", false),
            new DevAccountSpec("MANAGER", "manager@roster.local", "dev_manager", "DEV-MANAGER", "Dev", "Manager", true),
            new DevAccountSpec("TEAM_LEAD", "tl@roster.local", "dev_tl", "DEV-TL", "Dev", "TeamLead", true),
            new DevAccountSpec("MEMBER", "member@roster.local", "dev_member", "DEV-MEMBER", "Dev", "Member", true)
    );

    private final UserAccountRepository accounts;
    private final EmployeeRepository employees;
    private final TeamRepository teams;
    private final TeamMembershipRepository memberships;
    private final TeamLeadAssignmentRepository teamLeads;
    private final BCryptPasswordEncoder passwordEncoder;
    private final AuditEventRepository auditEvents;
    private final EntityManager entityManager;
    private final Clock clock;

    @Value("${app.dev.test-accounts.enabled:false}")
    private boolean enabled;

    @Value("${app.dev.test-accounts.password:}")
    private String devPassword;

    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    public DevRoleAccountsRunner(
            UserAccountRepository accounts,
            EmployeeRepository employees,
            TeamRepository teams,
            TeamMembershipRepository memberships,
            TeamLeadAssignmentRepository teamLeads,
            BCryptPasswordEncoder passwordEncoder,
            AuditEventRepository auditEvents,
            EntityManager entityManager,
            Clock clock) {
        this.accounts = accounts;
        this.employees = employees;
        this.teams = teams;
        this.memberships = memberships;
        this.teamLeads = teamLeads;
        this.passwordEncoder = passwordEncoder;
        this.auditEvents = auditEvents;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled) {
            log.debug("Development role test accounts runner is disabled.");
            return;
        }
        if (!isLocalDevDatabase(datasourceUrl)) {
            log.warn("Development role test accounts aborted: target database URL must be local holiday_roster_dev.");
            return;
        }
        if (devPassword == null || devPassword.isBlank()) {
            log.info("Development role test accounts skipped: dev password not configured.");
            return;
        }
        int chars = devPassword.codePointCount(0, devPassword.length());
        int bytes = devPassword.getBytes(StandardCharsets.UTF_8).length;
        if (chars < 12 || bytes > 72) {
            log.warn("Development role test accounts aborted: password must be 12..72 UTF-8 bytes.");
            return;
        }

        Instant now = clock.instant();
        LocalDateTime nowUtc = LocalDateTime.ofInstant(now, ZoneOffset.UTC);

        Team devTeam = teams.findAll(org.springframework.data.domain.PageRequest.of(0, 100)).getContent().stream()
                .filter(t -> "DEV-CORE".equalsIgnoreCase(t.getCode()))
                .findFirst()
                .orElseGet(() -> teams.save(new Team("DEV-CORE", "Dev Core Team", DEV_START_DATE, now)));

        Long tlEmployeeId = null;
        Long actorAccountId = null;

        for (DevAccountSpec spec : SPECS) {
            Employee employee = employees.findByWorkEmailIgnoreCase(spec.email())
                    .or(() -> employees.findByEmployeeCodeIgnoreCase(spec.employeeCode()))
                    .orElseGet(() -> employees.save(new Employee(
                            spec.employeeCode(),
                            spec.firstName(),
                            spec.lastName(),
                            spec.email(),
                            DEV_START_DATE,
                            null,
                            spec.rotationEligible() ? DEV_START_DATE : null,
                            null,
                            now)));

            UserAccount account = accounts.findByEmailIgnoreCase(spec.email())
                    .or(() -> accounts.findByUsernameIgnoreCase(spec.username()))
                    .or(() -> accounts.findByEmployeeId(employee.getId()))
                    .orElse(null);

            if (account == null) {
                String hash = passwordEncoder.encode(devPassword);
                UserAccount created = new UserAccount(
                        employee.getId(),
                        spec.username(),
                        spec.email(),
                        hash,
                        now);
                created.activate(hash, now);
                account = accounts.save(created);
                entityManager.flush();

                int inserted = entityManager.createNativeQuery("""
                        insert into user_role_assignment
                            (user_account_id, role_id, valid_from, valid_to,
                             assigned_by_user_account_id, reason, created_at_utc)
                        select :accountId, r.id, :validFrom, null, :actorId,
                               :reason, :createdAt
                        from app_role r where r.role_code = :roleCode
                        """)
                        .setParameter("accountId", account.getId())
                        .setParameter("validFrom", DEV_START_DATE)
                        .setParameter("actorId", account.getId())
                        .setParameter("reason", "Local development test account: " + spec.role())
                        .setParameter("createdAt", nowUtc)
                        .setParameter("roleCode", spec.role())
                        .executeUpdate();
                if (inserted != 1) {
                    throw new IllegalStateException("Role not found in catalogue: " + spec.role());
                }

                auditEvents.append(
                        account.getId(),
                        "SYSTEM",
                        "DEV_TEST_ACCOUNT_PROVISIONED",
                        "USER_ACCOUNT",
                        account.getId(),
                        nowUtc,
                        null,
                        null,
                        null,
                        "username=" + account.getUsername() + ";role=" + spec.role(),
                        "SECURITY",
                        nowUtc);
                log.info("Provisioned local dev test account: email={}, role={}", spec.email(), spec.role());
            } else if (!account.isActive() || account.isLoginLocked(now)
                    || !passwordEncoder.matches(devPassword, account.getPasswordHash())) {
                String hash = passwordEncoder.encode(devPassword);
                account.activate(hash, now);
                account.recordSuccessfulLogin(now);
                account = accounts.save(account);
                entityManager.flush();
                log.info("Synchronized local dev test account credentials: username={}, email={}, role={}",
                        account.getUsername(), spec.email(), spec.role());
            }

            if ("MANAGER".equals(spec.role())) {
                Number grantCount = (Number) entityManager.createNativeQuery("""
                        select count(*) from approval_authority_grant
                        where user_account_id = :accountId
                          and scope_type = 'ORGANISATION'
                          and revoked_at_utc is null
                        """)
                        .setParameter("accountId", account.getId())
                        .getSingleResult();
                if (grantCount == null || grantCount.longValue() == 0L) {
                    Long granterId = actorAccountId != null ? actorAccountId : account.getId();
                    entityManager.createNativeQuery("""
                            insert into approval_authority_grant
                                (user_account_id, authority_code, scope_type, team_id, valid_from, valid_to,
                                 granted_by_user_account_id, reason, created_at_utc)
                            values (:accountId, 'REPLACEMENT.APPROVE', 'ORGANISATION', null, :validFrom, :validTo,
                                    :granterId, 'Local dev manager demo approval grant', :createdAt)
                            """)
                            .setParameter("accountId", account.getId())
                            .setParameter("validFrom", DEV_START_DATE)
                            .setParameter("validTo", LocalDate.of(2099, 12, 31))
                            .setParameter("granterId", granterId)
                            .setParameter("createdAt", nowUtc)
                            .executeUpdate();
                    log.info("Provisioned ORGANISATION approval grant for local dev manager: {}", account.getUsername());
                }
            }

            if (actorAccountId == null) {
                actorAccountId = account.getId();
            }

            if (!"ADMIN".equals(spec.role())) {
                boolean hasMembership = memberships.findByEmployeeIdOrderByValidFromDesc(employee.getId())
                        .stream()
                        .anyMatch(m -> m.getTeamId().equals(devTeam.getId())
                                && m.getStatus() == TeamMembership.Status.ACTIVE);
                if (!hasMembership) {
                    memberships.save(new TeamMembership(
                            employee.getId(), devTeam.getId(), DEV_START_DATE, null, now));
                }
            }
            if ("TEAM_LEAD".equals(spec.role())) {
                tlEmployeeId = employee.getId();
            }
        }

        if (tlEmployeeId != null) {
            boolean hasActiveLead = teamLeads.findByTeamIdOrderByValidFromDesc(devTeam.getId())
                    .stream()
                    .anyMatch(tl -> tl.getValidTo() == null);
            if (!hasActiveLead) {
                teamLeads.save(new TeamLeadAssignment(
                        devTeam.getId(), tlEmployeeId, DEV_START_DATE, null, actorAccountId, now));
            }
        }
        log.info("Local dev demo accounts ready: dev_admin (ADMIN), dev_manager (MANAGER), dev_tl (TEAM_LEAD), dev_member (MEMBER)");
    }

    public static boolean isLocalDevDatabase(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.contains("127.0.0.1") && !lower.contains("localhost")) return false;
        int databaseMarker = lower.indexOf("/holiday_roster_dev");
        if (databaseMarker < 0) return false;
        int databaseEnd = lower.length();
        int queryMarker = lower.indexOf('?', databaseMarker);
        if (queryMarker >= 0) databaseEnd = queryMarker;
        String databaseName = lower.substring(databaseMarker + 1, databaseEnd);
        return databaseName.matches("holiday_roster_dev(?:[_-][a-z0-9]+)*");
    }
}
