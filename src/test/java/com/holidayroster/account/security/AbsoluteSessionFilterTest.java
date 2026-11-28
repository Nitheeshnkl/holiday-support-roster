package com.holidayroster.account.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.session.SessionRegistry;
import tools.jackson.databind.json.JsonMapper;

class AbsoluteSessionFilterTest {
    private static final Instant AUTHENTICATED_AT = Instant.parse("2026-01-01T00:00:00Z");

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void newlyAuthenticatedSessionRemainsValidBeforeTheAbsoluteBoundary() throws Exception {
        MutableClock clock = new MutableClock(AUTHENTICATED_AT.plus(Duration.ofHours(11)));
        MockHttpSession session = authenticatedSession();
        AtomicInteger reachedEndpoint = new AtomicInteger();

        invoke(clock, session, (request, response) -> reachedEndpoint.incrementAndGet());

        assertThat(reachedEndpoint).hasValue(1);
        assertThat(session.isInvalid()).isFalse();
    }

    @Test
    void expiresAtTwelveHoursAndRejectsProtectedEndpoint() throws Exception {
        MutableClock clock = new MutableClock(AUTHENTICATED_AT.plus(Duration.ofHours(12)));
        MockHttpSession session = authenticatedSession();
        MockHttpServletResponse response = invoke(clock, session, (request, result) ->
                ((HttpServletResponse) result).setStatus(200));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void repeatedActivityDoesNotExtendAbsoluteLifetime() throws Exception {
        MutableClock clock = new MutableClock(AUTHENTICATED_AT.plus(Duration.ofHours(10)));
        MockHttpSession session = authenticatedSession();
        AtomicInteger reachedEndpoint = new AtomicInteger();
        FilterChain chain = (request, response) -> reachedEndpoint.incrementAndGet();

        invoke(clock, session, chain);
        clock.advance(Duration.ofHours(1));
        invoke(clock, session, chain);
        clock.advance(Duration.ofHours(1));
        MockHttpServletResponse boundaryResponse = invoke(clock, session, chain);

        assertThat(reachedEndpoint).hasValue(2);
        assertThat(boundaryResponse.getStatus()).isEqualTo(401);
        assertThat(session.isInvalid()).isTrue();
    }

    private static MockHttpSession authenticatedSession() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AbsoluteSessionFilter.AUTHENTICATED_AT_ATTRIBUTE, AUTHENTICATED_AT);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("member", "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_MEMBER"))));
        return session;
    }

    private static MockHttpServletResponse invoke(MutableClock clock, MockHttpSession session,
            FilterChain chain) throws IOException, jakarta.servlet.ServletException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();
        new AbsoluteSessionFilter(clock, Duration.ofHours(12), mock(JsonMapper.class),
                mock(SessionRegistry.class)).doFilter(request, response, chain);
        return response;
    }

    private static final class MutableClock extends Clock {
        private Instant now;
        private MutableClock(Instant now) { this.now = now; }
        void advance(Duration duration) { now = now.plus(duration); }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
}
