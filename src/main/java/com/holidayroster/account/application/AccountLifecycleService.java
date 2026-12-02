package com.holidayroster.account.application;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.notification.application.EmailDeliveryService;
import com.holidayroster.notification.infrastructure.NotificationOutboxRepository;
import com.holidayroster.account.security.LoginThrottleService;
import com.holidayroster.shared.security.OrganizationAuthorization;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class AccountLifecycleService {
    private static final Logger logger = LoggerFactory.getLogger(AccountLifecycleService.class);
    private final EmployeeRepository employees;
    private final UserAccountRepository accounts;
    private final OrganizationAuthorization authorization;
    private final JdbcTemplate jdbc;
    private final BCryptPasswordEncoder passwordEncoder;
    private final AuditEventRepository audit;
    private final SessionRegistry sessions;
    private final Clock clock;
    private final EntityManager entityManager;
    private final EmailDeliveryService emailDelivery;
    private final NotificationOutboxRepository notificationOutbox;
    private final LoginThrottleService loginThrottle;
    private final SecureRandom random = new SecureRandom();

    public AccountLifecycleService(EmployeeRepository employees, UserAccountRepository accounts,
            OrganizationAuthorization authorization, JdbcTemplate jdbc,
            BCryptPasswordEncoder passwordEncoder, AuditEventRepository audit,
            SessionRegistry sessions, Clock clock, EntityManager entityManager,
            EmailDeliveryService emailDelivery, NotificationOutboxRepository notificationOutbox,
            LoginThrottleService loginThrottle) {
        this.employees = employees;
        this.accounts = accounts;
        this.authorization = authorization;
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.sessions = sessions;
        this.clock = clock;
        this.entityManager = entityManager;
        this.emailDelivery = emailDelivery;
        this.notificationOutbox = notificationOutbox;
        this.loginThrottle = loginThrottle;
    }

    @Transactional
    public void invite(long employeeId, String idempotencyKey, Authentication actor) {
        requireOrg(actor, "ACCOUNT.INVITE");
        Employee employee = employees.findByIdForUpdate(employeeId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Employee not found."));
        if (employee.getStatus() != Employee.Status.ACTIVE) {
            throw new OrganizationService.InvalidOrganizationState(
                    "Inactive employees cannot receive account invitations.");
        }
        UserAccount account = accounts.findByEmployeeId(employeeId).orElse(null);
        if (account == null) {
            throw new OrganizationService.OrganizationValidationException(
                    "The employee has no provisioned account.");
        }
        if (account.getStatus() == UserAccount.Status.ACTIVE) {
            throw new OrganizationService.InvalidOrganizationState("Account is already active.");
        }
        int firstUse = jdbc.update("""
                insert ignore into account_invitation_idempotency
                    (idempotency_key, employee_id, created_at_utc)
                values (?, ?, ?)
                """, idempotencyKey, employeeId, utcNow());
        if (firstUse == 0) {
            Long existingEmployee = jdbc.queryForObject(
                    "select employee_id from account_invitation_idempotency where idempotency_key = ?",
                    Long.class, idempotencyKey);
            if (!Long.valueOf(employeeId).equals(existingEmployee)) {
                throw new OrganizationService.InvalidOrganizationState(
                        "Idempotency key was already used for another employee.");
            }
            return;
        }
        String token = randomToken();
        consumeExistingTokens(account.getId(), "INVITATION");
        long invitationExpirySeconds = emailDelivery.invitationExpirySeconds();
        insertToken(account.getId(), "INVITATION", token, invitationExpirySeconds);
        String greeting = employees.findById(employeeId).map(Employee::getDisplayName)
                .map(name -> "Hello " + name + ",").orElse("Hello,");
        enqueueAccountEmail(account, "ACCOUNT_INVITATION",
                "account-invitation-" + sha256Hex(idempotencyKey),
                "Holiday roster account invitation",
                greeting + "\n\nYou have been invited to Holiday Roster.\n"
                        + "Activate your account within " + Math.max(1, invitationExpirySeconds / 3600)
                        + " hour(s): " + emailDelivery.actionUrl("/activate", token)
                        + "\n\nOpen the activation link, create a secure password, and sign in.");
        appendAudit(actor, "ACCOUNT_INVITATION_ISSUED", "USER_ACCOUNT", account.getId(),
                "employeeId=" + employeeId);
    }

    @Transactional
    public void requestPasswordReset(String email, String remoteAddress) {
        LoginThrottleService.PasswordResetDecision decision =
                loginThrottle.passwordResetAttempt(email, remoteAddress);
        if (decision == LoginThrottleService.PasswordResetDecision.IP_LIMITED) {
            throw new LoginThrottleService.PasswordResetRateLimitedException();
        }
        var requestedAccount = accounts.findByEmailIgnoreCase(email == null ? "" : email.trim());
        if (decision == LoginThrottleService.PasswordResetDecision.EMAIL_SUPPRESSED) return;
        requestedAccount.ifPresent(account -> {
            String token = randomToken();
            String resetUrl;
            try {
                resetUrl = emailDelivery.actionUrl("/reset-password", token);
            } catch (EmailDeliveryService.EmailDeliveryUnavailableException exception) {
                logger.error("Password reset email was not queued because app.public-base-url is not configured.");
                return;
            }
            consumeExistingTokens(account.getId(), "PASSWORD_RESET");
            insertToken(account.getId(), "PASSWORD_RESET", token, 30 * 60L);
            enqueueAccountEmail(account, "PASSWORD_RESET",
                    "password-reset-" + sha256Hex(token),
                    "Holiday roster password reset",
                    "Reset your password within 30 minutes: " + resetUrl);
        });
        // Intentionally non-enumerating: no account-specific response or success details.
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        validatePassword(newPassword);
        TokenRow row = findUnconsumedToken(token, "PASSWORD_RESET");
        if (row == null) throw new OrganizationService.OrganizationValidationException(
                "The password reset token is invalid or has expired.");
        UserAccount account = accounts.findById(row.userAccountId())
                .orElseThrow(() -> new OrganizationService.OrganizationValidationException(
                        "The password reset token is invalid or has expired."));
        account.recoverPassword(passwordEncoder.encode(newPassword), clock.instant());
        accounts.save(account);
        loginThrottle.recovered(account.getUsername());
        loginThrottle.passwordResetCompleted(account.getEmail());
        jdbc.update("update account_action_token set consumed_at_utc = ? where id = ?", utcNow(), row.id());
        expireSessions(account.getUsername());
        appendAudit(null, "ACCOUNT_PASSWORD_RESET", "USER_ACCOUNT", account.getId(), null);
    }

    @Transactional
    public void activateAccount(String token, String newPassword) {
        validatePassword(newPassword);
        TokenRow row = findUnconsumedToken(token, "INVITATION");
        if (row == null) throw new OrganizationService.OrganizationValidationException(
                "The account activation token is invalid or has expired.");
        UserAccount account = accounts.findById(row.userAccountId())
                .orElseThrow(() -> new OrganizationService.OrganizationValidationException(
                        "The account activation token is invalid or has expired."));
        employees.findById(account.getEmployeeId())
                .filter(employee -> employee.getStatus() == Employee.Status.ACTIVE)
                .orElseThrow(() -> new OrganizationService.InvalidOrganizationState(
                        "Inactive employees cannot activate their accounts."));
        account.activate(passwordEncoder.encode(newPassword), clock.instant());
        accounts.save(account);
        loginThrottle.recovered(account.getUsername());
        jdbc.update("update account_action_token set consumed_at_utc = ? where id = ?", utcNow(), row.id());
        appendAudit(null, "ACCOUNT_ACTIVATED", "USER_ACCOUNT", account.getId(), null);
    }

    @Transactional
    public AccountStatusView setAccountStatus(long employeeId, boolean active, String ifMatch,
            Authentication actor) {
        requireOrg(actor, "ACCOUNT.STATUS.MANAGE");
        Employee employee = employees.findByIdForUpdate(employeeId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Employee not found."));
        UserAccount account = accounts.findByEmployeeId(employeeId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Account not found."));
        if (active && account.getStatus() == UserAccount.Status.PENDING) {
            throw new OrganizationService.InvalidOrganizationState(
                    "Pending accounts must be activated using their invitation token.");
        }
        if (!OrganizationService.etag(employee.getRowVersion()).equals(ifMatch)) {
            throw new OrganizationService.InvalidOrganizationState("If-Match version is stale.");
        }
        Instant now = clock.instant();
        account.setStatus(active ? UserAccount.Status.ACTIVE : UserAccount.Status.DISABLED, now);
        accounts.save(account);
        employee.touch(now);
        entityManager.flush();
        expireSessions(account.getUsername());
        appendAudit(actor, active ? "ACCOUNT_ENABLED" : "ACCOUNT_DISABLED",
                "USER_ACCOUNT", account.getId(), "employeeId=" + employeeId);
        return new AccountStatusView(account.getId(), employeeId, active ? "ACTIVE" : "DISABLED",
                employee.getRowVersion());
    }

    private void requireOrg(Authentication actor, String permission) {
        if (!authorization.isOrganizationScoped(actor)
                || !authorization.hasPermission(actor, permission)) {
            throw new AccessDeniedException("Organization account permission required.");
        }
    }

    private void expireSessions(String username) {
        for (Object principal : sessions.getAllPrincipals()) {
            if (principal instanceof org.springframework.security.core.userdetails.UserDetails details
                    && username.equalsIgnoreCase(details.getUsername())) {
                for (SessionInformation session : sessions.getAllSessions(principal, false)) {
                    session.expireNow();
                }
            }
            if (principal instanceof org.springframework.security.core.Authentication authentication
                    && username.equalsIgnoreCase(authentication.getName())) {
                for (SessionInformation session : sessions.getAllSessions(principal, false)) {
                    session.expireNow();
                }
            }
        }
    }

    private void validatePassword(String password) {
        if (password == null) throw new AccountPasswordService.PasswordPolicyException();
        int characters = password.codePointCount(0, password.length());
        int bytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (characters < 12 || bytes > 72) throw new AccountPasswordService.PasswordPolicyException();
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private void enqueueAccountEmail(UserAccount account, String eventType, String eventKey,
            String subject, String body) {
        LocalDateTime now = utcNow();
        notificationOutbox.append(eventKey, eventType, "USER_ACCOUNT", account.getId(),
                null, null, account.getEmail(), subject, body,
                "PENDING", (short) 0, now, now, now);
    }

    private static String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable.", exception);
        }
    }

    private byte[] tokenHash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 unavailable.", exception);
        }
    }

    private void consumeExistingTokens(long accountId, String purpose) {
        jdbc.update("""
                update account_action_token set consumed_at_utc = ?
                where user_account_id = ? and purpose = ? and consumed_at_utc is null
                """, utcNow(), accountId, purpose);
    }

    private void insertToken(long accountId, String purpose, String token, long expirySeconds) {
        jdbc.update("""
                insert into account_action_token
                    (user_account_id, token_hash, purpose, expires_at_utc, consumed_at_utc, created_at_utc)
                values (?, ?, ?, ?, null, ?)
                """, accountId, tokenHash(token), purpose,
                LocalDateTime.ofInstant(clock.instant().plusSeconds(expirySeconds),
                        ZoneOffset.UTC), utcNow());
    }

    private TokenRow findUnconsumedToken(String token, String purpose) {
        if (token == null || token.isBlank()) return null;
        byte[] hash = tokenHash(token);
        LocalDateTime now = utcNow();
        return jdbc.query("""
                select id, user_account_id, expires_at_utc
                from account_action_token
                where token_hash = ? and purpose = ? and consumed_at_utc is null
                  and expires_at_utc >= ?
                order by id desc limit 1
                """, rs -> rs.next() ? new TokenRow(rs.getLong("id"), rs.getLong("user_account_id"))
                        : null, hash, purpose, now);
    }

    private LocalDateTime utcNow() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    private void appendAudit(Authentication actor, String action, String type, Long targetId, String reference) {
        Long actorId = actor == null ? null : accountId(actor);
        LocalDateTime now = utcNow();
        audit.append(actorId, actor == null ? "SYSTEM" : "USER", action, type, targetId, now,
                reference, null, null, null, "ACCOUNT", now);
    }

    private Long accountId(Authentication authentication) {
        return accounts.findByUsernameIgnoreCase(authentication.getName()).map(UserAccount::getId).orElse(null);
    }

    private record TokenRow(long id, long userAccountId) { }
    public record AccountStatusView(Long accountId, Long employeeId, String status, long rowVersion) { }
}
