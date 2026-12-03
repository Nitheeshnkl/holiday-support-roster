package com.holidayroster.account.web;

import com.holidayroster.account.application.AccountPasswordService;
import com.holidayroster.account.application.HelpOnboardingService;
import com.holidayroster.account.security.AbsoluteSessionFilter;
import com.holidayroster.account.security.AuthenticationDiagnosticLogger;
import com.holidayroster.account.security.LoginThrottleService;
import com.holidayroster.shared.web.CorrelationIdFilter;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Session endpoints use persisted accounts and the server-side HttpSession only. */
@RestController
public class SessionController {
    private final AuthenticationManager authenticationManager;
    private final UserAccountRepository accounts;
    private final EmployeeRepository employees;
    private final Clock clock;
    private final AccountPasswordService passwordService;
    private final SessionRegistry sessions;
    private final HelpOnboardingService onboarding;
    private final LoginThrottleService loginThrottle;
    private final HttpSessionSecurityContextRepository contexts = new HttpSessionSecurityContextRepository();
    public SessionController(
            AuthenticationManager authenticationManager,
            UserAccountRepository accounts,
            EmployeeRepository employees,
            Clock clock,
            AccountPasswordService passwordService,
            SessionRegistry sessions,
            HelpOnboardingService onboarding,
            LoginThrottleService loginThrottle) {
        this.authenticationManager = authenticationManager;
        this.accounts = accounts;
        this.employees = employees;
        this.clock = clock;
        this.passwordService = passwordService;
        this.sessions = sessions;
        this.onboarding = onboarding;
        this.loginThrottle = loginThrottle;
    }
    @PostMapping({"/api/v1/session/login", "/api/v2/session/login"})
    @Transactional
    public SessionView login(@Valid @RequestBody LoginInput input, HttpServletRequest request,
            HttpServletResponse response, CsrfToken csrfToken) {
        String requestId = CorrelationIdFilter.getCorrelationId(request);
        AuthenticationDiagnosticLogger.requestReceived(requestId, input.username(), "SessionController");
        AuthenticationDiagnosticLogger.csrf(requestId, input.username(), true);
        AuthenticationDiagnosticLogger.stage("AUTH_USER_LOOKUP_STARTED", requestId, "USER_LOOKUP",
                "SUCCESS", input.username(), null, "AuthenticationManager", null);
        loginThrottle.acquire(input.username(), request.getRemoteAddr());
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(input.username(), input.password()));
        } catch (AuthenticationException exception) {
            loginThrottle.failed(input.username(), request.getRemoteAddr());
            AuthenticationDiagnosticLogger.stage("AUTH_LOGIN_FAILURE", requestId, "AUTHENTICATION_PROVIDER",
                    "FAILURE", input.username(), exception, "AuthenticationManager", 401);
            throw new LoginThrottleService.LoginFailedException();
        }
        loginThrottle.succeeded(input.username(), request.getRemoteAddr());
        AuthenticationDiagnosticLogger.stage("AUTH_PASSWORD_VERIFICATION", requestId,
                "PASSWORD_VERIFICATION", "SUCCESS", input.username(), null,
                "DaoAuthenticationProvider", null);
        AuthenticationDiagnosticLogger.stage("AUTH_ROLE_LOADING", requestId, "ROLE_LOADING",
                "SUCCESS", authentication.getName(), null, "AccountAuthorityRepository", null);
        if (request.getSession(false) != null) request.changeSessionId();
        var authenticatedSession = request.getSession(true);
        authenticatedSession.setAttribute(AbsoluteSessionFilter.AUTHENTICATED_AT_ATTRIBUTE, clock.instant());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        var account = accounts.findByUsernameIgnoreCase(authentication.getName()).orElseThrow();
        account.recordSuccessfulLogin(clock.instant());
        accounts.save(account);
        sessions.registerNewSession(authenticatedSession.getId(), authentication.getPrincipal());
        AuthenticationDiagnosticLogger.stage("AUTH_SESSION_CREATION", requestId, "SESSION_CREATION",
                "SUCCESS", account.getUsername(), null, "HttpSessionSecurityContextRepository", 200);
        AuthenticationDiagnosticLogger.stage("AUTH_LOGIN_SUCCESS", requestId, "LOGIN", "SUCCESS",
                account.getUsername(), null, "SessionController", 200);
        return SessionView.from(account.getId(), account.getEmployeeId(), account.getUsername(),
                displayName(account), authentication, csrfToken.getToken(), onboarding.onboarding(authentication));
    }
    @PostMapping({"/api/v1/session/logout", "/api/v2/session/logout"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        String requestId = CorrelationIdFilter.getCorrelationId(request);
        if (request.getSession(false) != null) {
            sessions.removeSessionInformation(request.getSession(false).getId());
            request.getSession(false).invalidate();
        }
        SecurityContextHolder.clearContext();
        AuthenticationDiagnosticLogger.stage("AUTH_LOGOUT", requestId, "LOGOUT", "SUCCESS",
                null, null, "SessionController", 204);
    }
    @PostMapping({"/api/v1/session/password/change", "/api/v2/session/password/change"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void changePassword(
            @Valid @RequestBody PasswordChangeInput input,
            Authentication authentication,
            HttpServletRequest request) {
        var existingSession = request.getSession(false);
        String oldSessionId = existingSession == null ? null : existingSession.getId();
        passwordService.changePassword(input.currentPassword(), input.newPassword(), oldSessionId,
                CorrelationIdFilter.getCorrelationId(request), authentication);
        String newSessionId = request.changeSessionId();
        sessions.removeSessionInformation(oldSessionId);
        sessions.registerNewSession(newSessionId, authentication.getPrincipal());
    }
    @PostMapping({"/api/v1/session/username/change", "/api/v2/session/username/change"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void changeUsername(
            @Valid @RequestBody UsernameChangeInput input,
            Authentication authentication,
            HttpServletRequest request) {
        var existingSession = request.getSession(false);
        String oldSessionId = existingSession == null ? null : existingSession.getId();
        passwordService.changeUsername(input.currentPassword(), input.newUsername(),
                oldSessionId, authentication);
        request.changeSessionId();
    }
    @GetMapping({"/api/v1/session/me", "/api/v2/session/me"})
    public SessionView me(Authentication authentication, CsrfToken csrfToken) {
        var account = accounts.findByUsernameIgnoreCase(authentication.getName()).orElseThrow();
        return SessionView.from(account.getId(), account.getEmployeeId(), account.getUsername(),
                displayName(account), authentication, csrfToken.getToken(), onboarding.onboarding(authentication));
    }
    private String displayName(UserAccount account) {
        if (account.getEmployeeId() == null) return account.getUsername();
        return employees.findById(account.getEmployeeId())
                .map(Employee::getDisplayName)
                .orElseThrow(() -> new IllegalStateException("Authenticated account references a missing employee."));
    }
    public record LoginInput(@NotBlank @Size(max = 255) String username, @NotBlank String password) { }
    public record PasswordChangeInput(@NotEmpty String currentPassword, @NotEmpty @Size(min = 12, max = 72) String newPassword) { }
    public record UsernameChangeInput(@NotEmpty String currentPassword,
                                      @NotBlank @Size(min = 3, max = 100) String newUsername) { }
    public record CurrentUser(Long id, Long employeeId, String displayName, List<String> roles, List<String> permissions, List<String> scopes) { }
    public record SessionView(CurrentUser user, String csrfToken,
                              HelpOnboardingService.OnboardingView onboarding) {
        static SessionView from(Long id, Long employeeId, String username, String displayName, Authentication auth,
                String token, HelpOnboardingService.OnboardingView onboarding) {
            List<String> all = auth.getAuthorities().stream().map(a -> a.getAuthority()).sorted().toList();
            return new SessionView(new CurrentUser(id, employeeId, displayName,
                    all.stream().filter(a -> a.startsWith("ROLE_")).toList(),
                    all.stream().filter(a -> !a.startsWith("ROLE_") && !a.startsWith("SCOPE:")).toList(),
                    all.stream().filter(a -> a.startsWith("SCOPE:")).toList()), token, onboarding);
        }
    }
}
