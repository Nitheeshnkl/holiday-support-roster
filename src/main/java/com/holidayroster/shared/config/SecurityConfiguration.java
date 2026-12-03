package com.holidayroster.shared.config;

import com.holidayroster.shared.web.ApiError;
import com.holidayroster.shared.web.CorrelationIdFilter;
import com.holidayroster.account.security.AuthenticationDiagnosticLogger;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.beans.factory.ObjectProvider;
import com.holidayroster.account.security.AccountUserDetailsService;
import com.holidayroster.account.security.AbsoluteSessionFilter;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.application.OrganizationBusinessDatePolicy;
import com.holidayroster.account.infrastructure.AccountAuthorityRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.session.ConcurrentSessionFilter;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.security.web.csrf.CsrfException;

@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {

    private static final String[] PUBLIC_POST_PATHS = {
            "/api/v1/session/login",
            "/api/v1/password-reset-requests",
            "/api/v1/password-resets",
            "/api/v1/account-activations",
            "/api/v2/session/login",
            "/api/v2/password-reset-requests",
            "/api/v2/password-resets",
            "/api/v2/account-activations"
    };

    @Bean
    UserDetailsService accountUserDetailsService(ObjectProvider<UserAccountRepository> accounts,
            ObjectProvider<AccountAuthorityRepository> authorities,
            ObjectProvider<EmployeeRepository> employees, Clock clock,
            OrganizationBusinessDatePolicy businessDates) {
        return new AccountUserDetailsService(accounts, authorities, employees, clock, businessDates);
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    @Bean
    HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    SecurityFilterChain applicationSecurity(
            HttpSecurity http,
            JsonMapper objectMapper,
            SessionRegistry sessionRegistry,
            Clock clock,
            @Value("${security.session.absolute-timeout:12h}") Duration absoluteTimeout) throws Exception {
        AuthenticationEntryPoint authenticationEntryPoint = (request, response, exception) ->
                writeError(request, response, objectMapper, 401,
                        "UNAUTHORIZED", "Authentication required.");
        AccessDeniedHandler accessDeniedHandler = (request, response, exception) ->
                writeAccessDenied(request, response, objectMapper, exception);

        http
                .cors(AbstractHttpConfigurer::disable)
                .csrf(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionFixation(fixation -> fixation.migrateSession()))
                .addFilterAt(new ConcurrentSessionFilter(sessionRegistry, event -> {
                    if (event.getRequest().getSession(false) != null) {
                        event.getRequest().getSession(false).invalidate();
                    }
                    writeError(event.getRequest(), event.getResponse(), objectMapper, 401,
                            "SESSION_REVOKED", "Session is no longer active.");
                }), ConcurrentSessionFilter.class)
                .addFilterBefore(new AbsoluteSessionFilter(clock, absoluteTimeout, objectMapper,
                        sessionRegistry), CsrfFilter.class)
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'"))
                        .frameOptions(frame -> frame.deny())
                        .contentTypeOptions(Customizer.withDefaults())
                        .referrerPolicy(referrer -> referrer.policy(
                                org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31_536_000)))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.POST, PUBLIC_POST_PATHS).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v2/session/csrf", "/api/v1/session/csrf",
                                "/api/v2/session/dev-accounts", "/api/v1/session/dev-accounts").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);

        return http.build();
    }

    private static void writeError(
            HttpServletRequest request,
            HttpServletResponse response,
            JsonMapper objectMapper,
            int status,
            String code,
            String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), new ApiError(
                code, message, null, CorrelationIdFilter.getCorrelationId(request), Instant.now()));
    }

    private static void writeAccessDenied(
            HttpServletRequest request,
            HttpServletResponse response,
            JsonMapper objectMapper,
            org.springframework.security.access.AccessDeniedException exception) throws IOException {
        if (exception instanceof CsrfException) {
            AuthenticationDiagnosticLogger.csrf(
                    CorrelationIdFilter.getCorrelationId(request), null, false);
            writeError(request, response, objectMapper, 403,
                    "FORBIDDEN", "CSRF validation failed.");
            return;
        }
        writeError(request, response, objectMapper, 403,
                "FORBIDDEN", "Access denied.");
    }
}
