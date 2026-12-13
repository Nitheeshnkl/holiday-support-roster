package com.holidayroster.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class LegacyApiDeprecationFilterTest {

    private final LegacyApiDeprecationFilter filter = new LegacyApiDeprecationFilter();

    @Test
    void dualMappedLegacyEndpointsEmitDeprecationAndVerifiedSuccessorLinkWithoutSunset() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/holidays");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getHeader("Deprecation")).isEqualTo("true");
        assertThat(response.getHeader("Link")).isEqualTo("</api/v2/holidays>; rel=\"successor-version\"");
        assertThat(response.getHeader("Sunset")).isNull();
        verify(chain).doFilter(request, response);
    }

    @Test
    void legacyEmployeeEndpointEmitsDeprecationWithoutMismatchedSuccessorLink() throws Exception {
        for (String path : new String[] {
                "/api/v1/employees",
                "/api/v1/employees/42",
                "/api/v1/teams",
                "/api/v1/employees/42/team-memberships"
        }) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
            MockHttpServletResponse response = new MockHttpServletResponse();
            FilterChain chain = mock(FilterChain.class);

            filter.doFilter(request, response, chain);

            assertThat(response.getHeader("Deprecation")).isEqualTo("true");
            assertThat(response.getHeader("Link")).as("No Link header for %s due to contract differences", path)
                    .isNull();
            assertThat(response.getHeader("Sunset")).isNull();
            verify(chain).doFilter(request, response);
        }
    }

    @Test
    void v1EmployeeLifecycleAndRoleAssignmentEndpointsEmitExactSuccessorLinks() throws Exception {
        MockHttpServletRequest inviteReq = new MockHttpServletRequest("POST", "/api/v1/employees/42/invitations");
        MockHttpServletResponse inviteRes = new MockHttpServletResponse();
        filter.doFilter(inviteReq, inviteRes, mock(FilterChain.class));
        assertThat(inviteRes.getHeader("Deprecation")).isEqualTo("true");
        assertThat(inviteRes.getHeader("Link"))
                .isEqualTo("</api/v2/employees/42/invitations>; rel=\"successor-version\"");

        MockHttpServletRequest roleReq = new MockHttpServletRequest("GET", "/api/v1/employees/42/role-assignments");
        MockHttpServletResponse roleRes = new MockHttpServletResponse();
        filter.doFilter(roleReq, roleRes, mock(FilterChain.class));
        assertThat(roleRes.getHeader("Deprecation")).isEqualTo("true");
        assertThat(roleRes.getHeader("Link"))
                .isEqualTo("</api/v2/employees/42/role-assignments>; rel=\"successor-version\"");
    }

    @Test
    void v2EndpointsDoNotEmitDeprecationHeaders() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v2/employees");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getHeader("Deprecation")).isNull();
        assertThat(response.getHeader("Link")).isNull();
        assertThat(response.getHeader("Sunset")).isNull();
        verify(chain).doFilter(request, response);
    }
}
