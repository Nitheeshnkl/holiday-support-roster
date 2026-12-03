package com.holidayroster.account.security;

import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

public final class AuthenticationDiagnosticLogger {
    public static final String REQUEST_ID_MDC_KEY = "requestId";
    private static final Logger log = LoggerFactory.getLogger(AuthenticationDiagnosticLogger.class);

    private AuthenticationDiagnosticLogger() {
    }

    public static void requestReceived(String requestId, String username, String component) {
        info("AUTH_LOGIN_REQUEST_RECEIVED", requestId, "LOGIN_REQUEST", "SUCCESS", username, null, component, 200);
    }

    public static void csrf(String requestId, String username, boolean valid) {
        if (valid) {
            info("AUTH_CSRF_VALIDATION", requestId, "CSRF", "SUCCESS", username, null,
                    "SpringSecurityCsrfFilter", 200);
        } else {
            warn("AUTH_CSRF_VALIDATION", requestId, "CSRF", "FAILURE", username, null,
                    "SpringSecurityCsrfFilter", 403);
        }
    }

    public static void stage(String event, String requestId, String stage, String outcome,
            String username, Exception exception, String component, Integer httpStatus) {
        if ("FAILURE".equals(outcome) && exception != null) {
            warn(event, requestId, stage, outcome, username, exception, component, httpStatus);
        } else if ("FAILURE".equals(outcome)) {
            warn(event, requestId, stage, outcome, username, null, component, httpStatus);
        } else {
            info(event, requestId, stage, outcome, username, null, component, httpStatus);
        }
    }

    public static void unexpected(String event, String requestId, String stage, String username,
            Exception exception, String component, int httpStatus) {
        String root = rootCauseMessage(exception);
        log.error("event={} requestId={} stage={} outcome=FAILURE username={} "
                        + "exception={} message={} component={} httpStatus={}",
                event, requestId(requestId), stage, sanitizedUsername(username),
                exception == null ? "none" : exception.getClass().getName(),
                root, component, httpStatus);
    }

    private static void info(String event, String requestId, String stage, String outcome,
            String username, Exception exception, String component, Integer httpStatus) {
        log.info("event={} requestId={} stage={} outcome={} username={} component={} httpStatus={}",
                event, requestId(requestId), stage, outcome, sanitizedUsername(username),
                component, httpStatus == null ? "-" : httpStatus);
    }

    private static void warn(String event, String requestId, String stage, String outcome,
            String username, Exception exception, String component, Integer httpStatus) {
        if (exception == null) {
            log.warn("event={} requestId={} stage={} outcome={} username={} component={} httpStatus={}",
                    event, requestId(requestId), stage, outcome, sanitizedUsername(username),
                    component, httpStatus == null ? "-" : httpStatus);
        } else {
            log.warn("event={} requestId={} stage={} outcome={} username={} exception={} message={} component={} httpStatus={}",
                    event, requestId(requestId), stage, outcome, sanitizedUsername(username),
                    exception.getClass().getName(), rootCauseMessage(exception),
                    component, httpStatus == null ? "-" : httpStatus);
        }
    }

    private static String requestId(String requestId) {
        if (requestId != null && !requestId.isBlank()) return requestId;
        String mdcRequestId = MDC.get(REQUEST_ID_MDC_KEY);
        return mdcRequestId == null ? "-" : mdcRequestId;
    }

    private static String sanitizedUsername(String username) {
        if (username == null || username.isBlank()) return "-";
        String sanitized = username.trim().replaceAll("[\\r\\n\\t]", "_");
        if (sanitized.length() > 128) sanitized = sanitized.substring(0, 128);
        return sanitized.toLowerCase(Locale.ROOT);
    }

    private static String rootCauseMessage(Exception exception) {
        Throwable root = exception;
        while (root.getCause() != null) root = root.getCause();
        String message = root.getMessage();
        if (message == null || message.isBlank()) return "No additional message.";
        String sanitized = message.replaceAll("[\\r\\n\\t]", " ").trim();
        return sanitized.length() > 300 ? sanitized.substring(0, 300) : sanitized;
    }
}
