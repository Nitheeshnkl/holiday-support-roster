package com.holidayroster.account.application;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountPasswordService {
    private final UserAccountRepository accounts;
    private final BCryptPasswordEncoder passwordEncoder;
    private final SessionRegistry sessions;
    private final Clock clock;
    private final AuditEventRepository auditEvents;

    public AccountPasswordService(
            UserAccountRepository accounts,
            BCryptPasswordEncoder passwordEncoder,
            SessionRegistry sessions,
            Clock clock,
            AuditEventRepository auditEvents) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.sessions = sessions;
        this.clock = clock;
        this.auditEvents = auditEvents;
    }

    @Transactional
    public void changePassword(
            String currentPassword, String newPassword, String currentSessionId,
            String correlationId, Authentication authentication) {
        UserAccount account = accounts.findByUsernameIgnoreCase(authentication.getName())
                .orElseThrow(() -> new InvalidCurrentPasswordException());
        if (!passwordEncoder.matches(currentPassword, account.getPasswordHash())) {
            throw new InvalidCurrentPasswordException();
        }
        validateNewPassword(newPassword);
        var now = clock.instant();
        account.changePassword(passwordEncoder.encode(newPassword), now);
        accounts.save(account);
        LocalDateTime eventTime = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        auditEvents.append(account.getId(), "USER", "ACCOUNT.PASSWORD_CHANGED", "USER_ACCOUNT", account.getId(),
                eventTime, null, correlationId, null, null, "ACCOUNT", eventTime);
        for (SessionInformation session : sessions.getAllSessions(authentication.getPrincipal(), false)) {
            if (!Objects.equals(currentSessionId, session.getSessionId())) {
                session.expireNow();
            }
        }
    }

    @Transactional
    public void changeUsername(String currentPassword, String newUsername,
            String currentSessionId, Authentication authentication) {
            boolean admin = authentication.getAuthorities().stream()
                    .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
            if (admin) throw new AccessDeniedException("Admin account usernames are protected.");
            UserAccount account = accounts.findByUsernameIgnoreCase(authentication.getName())
                    .orElseThrow(() -> new InvalidCurrentPasswordException());
            if (!passwordEncoder.matches(currentPassword, account.getPasswordHash())) {
                throw new InvalidCurrentPasswordException();
            }
            if (newUsername == null || newUsername.isBlank() || newUsername.trim().length() > 100) {
                throw new UsernamePolicyException();
            }
            String normalized = newUsername.trim();
            if (accounts.findByUsernameIgnoreCase(normalized).isPresent()
                    && !normalized.equalsIgnoreCase(account.getUsername())) {
                throw new UsernamePolicyException();
            }
            account.changeUsername(normalized, clock.instant());
            accounts.save(account);
            auditEvents.append(account.getId(), "USER", "ACCOUNT.USERNAME_CHANGED",
                    "USER_ACCOUNT", account.getId(), LocalDateTime.ofInstant(clock.instant(), java.time.ZoneOffset.UTC),
                    null, null, null, null, "ACCOUNT",
                    LocalDateTime.ofInstant(clock.instant(), java.time.ZoneOffset.UTC));
            for (SessionInformation session : sessions.getAllSessions(authentication.getPrincipal(), false)) {
                if (!java.util.Objects.equals(currentSessionId, session.getSessionId())) {
                    session.expireNow();
                }
            }
    }

    private static void validateNewPassword(String password) {
        int characters = password.codePointCount(0, password.length());
        int bytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (characters < 12 || bytes > 72) {
            throw new PasswordPolicyException();
        }
    }

    public static final class InvalidCurrentPasswordException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    public static final class PasswordPolicyException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
    public static final class UsernamePolicyException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
