package com.holidayroster.account.security;

import com.holidayroster.shared.web.ApiError;
import com.holidayroster.shared.web.CorrelationIdFilter;
import com.holidayroster.account.security.AuthenticationDiagnosticLogger;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

public final class AbsoluteSessionFilter extends OncePerRequestFilter {
    public static final String AUTHENTICATED_AT_ATTRIBUTE =
            AbsoluteSessionFilter.class.getName() + ".authenticatedAt";

    private final Clock clock;
    private final Duration lifetime;
    private final JsonMapper objectMapper;
    private final SessionRegistry sessions;

    public AbsoluteSessionFilter(Clock clock, Duration lifetime, JsonMapper objectMapper,
            SessionRegistry sessions) {
        this.clock = clock;
        this.lifetime = lifetime;
        this.objectMapper = objectMapper;
        this.sessions = sessions;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        var session = request.getSession(false);
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal()) || session == null) {
            filterChain.doFilter(request, response);
            return;
        }
        AuthenticationDiagnosticLogger.stage("AUTH_SESSION_VALIDATION", CorrelationIdFilter.getCorrelationId(request),
                "SESSION_VALIDATION", "SUCCESS", authentication.getName(), null,
                "AbsoluteSessionFilter", 200);

        Instant authenticatedAt = session.getAttribute(AUTHENTICATED_AT_ATTRIBUTE) instanceof Instant saved
                ? saved : Instant.ofEpochMilli(session.getCreationTime());
        if (session.getAttribute(AUTHENTICATED_AT_ATTRIBUTE) == null) {
            session.setAttribute(AUTHENTICATED_AT_ATTRIBUTE, authenticatedAt);
        }
        if (!clock.instant().isBefore(authenticatedAt.plus(lifetime))) {
            AuthenticationDiagnosticLogger.stage("AUTH_SESSION_VALIDATION", CorrelationIdFilter.getCorrelationId(request),
                    "SESSION_VALIDATION", "FAILURE", authentication.getName(),
                    null, "AbsoluteSessionFilter", 401);
            SecurityContextHolder.clearContext();
            sessions.removeSessionInformation(session.getId());
            session.invalidate();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            objectMapper.writeValue(response.getOutputStream(), new ApiError(
                    "SESSION_EXPIRED", "Authentication required.", null,
                    CorrelationIdFilter.getCorrelationId(request), clock.instant()));
            return;
        }
        filterChain.doFilter(request, response);
    }
}
