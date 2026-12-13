package com.holidayroster.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Emits non-breaking RFC 8594 deprecation headers on legacy {@code /api/v1/**} endpoints.
 *
 * <p>All {@code /api/v1/**} endpoints remain fully operational with unchanged request/response
 * contracts, status codes, authentication, and authorization. No {@code Sunset} header is emitted.
 * A {@code Link: <...>; rel="successor-version"} header is included only when a verified
 * contract-compatible {@code /api/v2/**} endpoint exists.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class LegacyApiDeprecationFilter extends OncePerRequestFilter {

    private static final String V1_PREFIX = "/api/v1/";
    private static final String V2_PREFIX = "/api/v2/";

    private static final List<Pattern> VERIFIED_EXACT_SUCCESSOR_PATTERNS = List.of(
            Pattern.compile("^/api/v1/session/(login|logout|password/change|username/change|me|csrf|dev-accounts)$"),
            Pattern.compile("^/api/v1/employees/[^/]+/(invitations|account-status|role-assignments)$"),
            Pattern.compile("^/api/v1/(password-reset-requests|password-resets|account-activations)$"),
            Pattern.compile("^/api/v1/authorization/roles$"),
            Pattern.compile("^/api/v1/authorization/approval-grants(/.*)?$"),
            Pattern.compile("^/api/v1/holidays(/.*)?$"),
            Pattern.compile("^/api/v1/roster-periods(/.*)?$"),
            Pattern.compile("^/api/v1/roster-versions/[^/]+(/.*)?$"),
            Pattern.compile("^/api/v1/assignments/[^/]+/(replace|explanation)$"),
            Pattern.compile("^/api/v1/availability(/.*)?$"),
            Pattern.compile("^/api/v1/replacement-requests(/.*)?$"),
            Pattern.compile("^/api/v1/standby-activations$"),
            Pattern.compile("^/api/v1/handover-reports(/.*)?$"),
            Pattern.compile("^/api/v1/notifications(/.*)?$"),
            Pattern.compile("^/api/v1/audit-events$"),
            Pattern.compile("^/api/v1/duty-history$")
    );

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String contextPath = request.getContextPath();
        String uri = request.getRequestURI();
        String path = (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath))
                ? uri.substring(contextPath.length())
                : uri;

        if (path.startsWith(V1_PREFIX)) {
            response.setHeader("Deprecation", "true");
            String successor = resolveVerifiedSuccessorPath(path);
            if (successor != null) {
                String prefix = contextPath == null ? "" : contextPath;
                response.setHeader("Link", "<" + prefix + successor + ">; rel=\"successor-version\"");
            }
        }

        filterChain.doFilter(request, response);
    }

    static String resolveVerifiedSuccessorPath(String path) {
        if (path == null || !path.startsWith(V1_PREFIX)) {
            return null;
        }
        for (Pattern pattern : VERIFIED_EXACT_SUCCESSOR_PATTERNS) {
            if (pattern.matcher(path).matches()) {
                return V2_PREFIX + path.substring(V1_PREFIX.length());
            }
        }
        return null;
    }
}
