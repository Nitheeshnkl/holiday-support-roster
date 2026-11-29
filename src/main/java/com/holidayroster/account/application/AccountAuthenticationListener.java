package com.holidayroster.account.application;

import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import java.time.Clock;
import java.time.Duration;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AccountAuthenticationListener {
    private final UserAccountRepository accounts;
    private final Clock clock;
    private final int failureThreshold;
    private final Duration lockDuration;

    public AccountAuthenticationListener(UserAccountRepository accounts, Clock clock,
            Environment environment) {
        this.accounts = accounts;
        this.clock = clock;
        this.failureThreshold = environment.getProperty(
                "security.login-throttle.account-failure-threshold", Integer.class, 10);
        this.lockDuration = Duration.ofSeconds(environment.getProperty(
                "security.login-throttle.account-lock-seconds", Integer.class, 900));
    }

    @EventListener
    @Transactional
    public void onBadCredentials(AuthenticationFailureBadCredentialsEvent event) {
        String identity = event.getAuthentication().getName();
        accounts.findByIdentityForUpdate(identity)
                .ifPresent(account -> {
                    account.recordFailedLogin(clock.instant(), failureThreshold, lockDuration);
                    accounts.save(account);
                });
    }
}
