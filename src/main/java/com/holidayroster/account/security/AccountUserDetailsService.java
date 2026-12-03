package com.holidayroster.account.security;

import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.account.infrastructure.AccountAuthorityRepository;
import com.holidayroster.organization.application.OrganizationBusinessDatePolicy;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import java.util.ArrayList;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import java.time.Clock;

/** Resolves identities from persisted accounts only; roles remain deny-by-default until provisioned. */
public class AccountUserDetailsService implements UserDetailsService {
    private final ObjectProvider<UserAccountRepository> accounts;
    private final ObjectProvider<AccountAuthorityRepository> authorities;
    private final ObjectProvider<EmployeeRepository> employees;
    private final Clock clock;
    private final OrganizationBusinessDatePolicy businessDates;
    public AccountUserDetailsService(ObjectProvider<UserAccountRepository> accounts,
            ObjectProvider<AccountAuthorityRepository> authorities,
            ObjectProvider<EmployeeRepository> employees, Clock clock,
            OrganizationBusinessDatePolicy businessDates) {
        this.accounts = accounts;
        this.authorities = authorities;
        this.employees = employees;
        this.clock = clock;
        this.businessDates = businessDates;
    }
    @Override public UserDetails loadUserByUsername(String username) {
        AuthenticationDiagnosticLogger.stage("AUTH_USER_LOOKUP_STARTED", null, "USER_LOOKUP", "SUCCESS",
                username, null, "AccountUserDetailsService", null);
        UserAccountRepository repository = accounts.getIfAvailable();
        if (repository == null) throw new UsernameNotFoundException("Account authentication is not configured.");
        UserAccount account = repository.findByUsernameIgnoreCase(username)
                .or(() -> repository.findByEmailIgnoreCase(username))
                .orElseThrow(() -> {
                    AuthenticationDiagnosticLogger.stage("AUTH_USER_LOOKUP_COMPLETED", null,
                            "USER_LOOKUP", "FAILURE", username,
                            new UsernameNotFoundException("Account not found."),
                            "AccountUserDetailsService", 401);
                    return new UsernameNotFoundException("Invalid credentials.");
                });
        AuthenticationDiagnosticLogger.stage("AUTH_USER_LOOKUP_COMPLETED", null, "USER_LOOKUP", "SUCCESS",
                account.getUsername(), null, "AccountUserDetailsService", null);
        if (!account.isActive()) {
            AuthenticationDiagnosticLogger.stage("AUTH_ACCOUNT_STATUS_VALIDATION", null,
                    "ACCOUNT_STATUS", "FAILURE", account.getUsername(),
                    new UsernameNotFoundException("Account is disabled."),
                    "AccountUserDetailsService", 401);
            throw new UsernameNotFoundException("Invalid credentials.");
        }
        AuthenticationDiagnosticLogger.stage("AUTH_ACCOUNT_STATUS_VALIDATION", null,
                "ACCOUNT_STATUS", "SUCCESS", account.getUsername(), null,
                "AccountUserDetailsService", null);
        if (account.isLoginLocked(clock.instant())) {
            AuthenticationDiagnosticLogger.stage("AUTH_ACCOUNT_STATUS_VALIDATION", null,
                    "ACCOUNT_LOCK", "FAILURE", account.getUsername(),
                    new UsernameNotFoundException("Account is temporarily locked."),
                    "AccountUserDetailsService", 401);
            throw new UsernameNotFoundException("Invalid credentials.");
        }
        EmployeeRepository employeeRepository = employees.getIfAvailable();
        if (employeeRepository == null || employeeRepository.findById(account.getEmployeeId())
                .filter(employee -> employee.getStatus()
                        == com.holidayroster.organization.domain.Employee.Status.ACTIVE)
                .isEmpty()) {
            throw new UsernameNotFoundException("Invalid credentials.");
        }
        List<SimpleGrantedAuthority> resolved = new ArrayList<>();
        resolved.add(new SimpleGrantedAuthority("SCOPE:OWN:" + account.getEmployeeId()));
        AccountAuthorityRepository authorityRepository = authorities.getIfAvailable();
        if (authorityRepository != null) {
            java.time.LocalDate businessDate = businessDates.today();
            List<String> roles = authorityRepository.effectiveRoleCodes(account.getId(), businessDate);
            roles.forEach(role -> resolved.add(new SimpleGrantedAuthority("ROLE_" + role)));
            authorityRepository.effectivePermissionCodes(account.getId(), businessDate)
                    .forEach(permission -> resolved.add(new SimpleGrantedAuthority(permission)));
            List<String> approvalScopes = authorityRepository.effectiveReplacementApprovalScopes(
                    account.getId(), businessDate);
            if (!approvalScopes.isEmpty()) {
                resolved.add(new SimpleGrantedAuthority("REPLACEMENT.APPROVE"));
                approvalScopes.forEach(scope -> {
                    if (scope.startsWith("TEAM:")) {
                        resolved.add(new SimpleGrantedAuthority("SCOPE:REPLACEMENT:" + scope));
                    } else if (scope.equals("ORGANISATION:")) {
                        resolved.add(new SimpleGrantedAuthority("SCOPE:REPLACEMENT:ORGANISATION"));
                    }
                });
            }
            if (roles.contains("ADMIN")) resolved.add(new SimpleGrantedAuthority("SCOPE:ORG"));
            if (roles.contains("MANAGER")) {
                resolved.add(new SimpleGrantedAuthority("SCOPE:ORG"));
                resolved.add(new SimpleGrantedAuthority("SCOPE:REPLACEMENT:ORGANISATION"));
            }
            authorityRepository.effectiveTeamLeadTeamIds(account.getEmployeeId(), businessDate)
                    .forEach(team -> resolved.add(new SimpleGrantedAuthority("SCOPE:TEAM:" + team)));
        }
        return User.withUsername(account.getUsername()).password(account.getPasswordHash())
                .authorities(resolved)
                .build();
    }
}
