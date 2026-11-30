package com.tmc.attendance.audit.rbac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tmc.attendance.contracts.AuditRecord;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** Unit test cho RbacHandlerInterceptor: fail-closed 401/403, self-only check cho EMPLOYEE, ghi audit log. */
class RbacHandlerInterceptorTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC);

    private static final List<RbacRouteRule> RULES = List.of(
            new RbacRouteRule("GET", "/api/audit/**", Permission.AUDIT_READ),
            new RbacRouteRule("GET", "/api/audit", Permission.AUDIT_READ),
            new RbacRouteRule("GET", "/api/attendance/count", Permission.ATTENDANCE_READ_ALL),
            new RbacRouteRule("GET", "/api/attendance", Permission.ATTENDANCE_READ_SELF));

    @Test
    void returns401AndAuditsWhenHeadersAreMissing() throws Exception {
        List<AuditRecord> logs = new ArrayList<>();
        RbacHandlerInterceptor interceptor = newInterceptor(logs, true);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/audit");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertFalse(allowed);
        assertEquals(401, response.getStatus());
        assertEquals(1, logs.size());
        assertEquals(RbacHandlerInterceptor.ACTION_RBAC_UNAUTHENTICATED, logs.get(0).action());
        assertEquals("anonymous", logs.get(0).actor());
    }

    @Test
    void returns403AndAuditsWhenEmployeeAccessesAuditEndpoint() throws Exception {
        List<AuditRecord> logs = new ArrayList<>();
        RbacHandlerInterceptor interceptor = newInterceptor(logs, true);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/audit");
        request.addHeader(RbacHttpHeaders.ACTOR_ID, "E0001");
        request.addHeader(RbacHttpHeaders.ACTOR_ROLE, "EMPLOYEE");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertFalse(allowed);
        assertEquals(403, response.getStatus());
        assertEquals(1, logs.size());
        assertEquals(DefaultRbacAuthorizer.ACTION_RBAC_DENIED, logs.get(0).action());
        assertEquals("E0001", logs.get(0).actor());
    }

    @Test
    void allowsHrToReadAuditEndpointAndAttachesActorPrincipal() throws Exception {
        List<AuditRecord> logs = new ArrayList<>();
        RbacHandlerInterceptor interceptor = newInterceptor(logs, true);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/audit");
        request.addHeader(RbacHttpHeaders.ACTOR_ID, "HR01");
        request.addHeader(RbacHttpHeaders.ACTOR_ROLE, "hr");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertTrue(allowed);
        assertEquals(new ActorPrincipal("HR01", Role.HR), request.getAttribute(RbacHttpHeaders.ACTOR_ATTR));
        assertTrue(logs.isEmpty());
    }

    @Test
    void employeeCanReadOwnAttendanceButNotAnotherEmployee() throws Exception {
        List<AuditRecord> logs = new ArrayList<>();
        RbacHandlerInterceptor interceptor = newInterceptor(logs, true);

        MockHttpServletRequest selfRequest = new MockHttpServletRequest("GET", "/api/attendance");
        selfRequest.setParameter("employeeId", "E0001");
        selfRequest.addHeader(RbacHttpHeaders.ACTOR_ID, "E0001");
        selfRequest.addHeader(RbacHttpHeaders.ACTOR_ROLE, "EMPLOYEE");
        assertTrue(interceptor.preHandle(selfRequest, new MockHttpServletResponse(), new Object()));

        MockHttpServletRequest otherRequest = new MockHttpServletRequest("GET", "/api/attendance");
        otherRequest.setParameter("employeeId", "E0002");
        otherRequest.addHeader(RbacHttpHeaders.ACTOR_ID, "E0001");
        otherRequest.addHeader(RbacHttpHeaders.ACTOR_ROLE, "EMPLOYEE");
        MockHttpServletResponse otherResponse = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(otherRequest, otherResponse, new Object()));
        assertEquals(403, otherResponse.getStatus());
        assertEquals(1, logs.size());
        assertEquals(DefaultRbacAuthorizer.ACTION_RBAC_DENIED, logs.get(0).action());
    }

    @Test
    void guardCanReadAnyEmployeeAttendanceAndUnmatchedRoutesBypass() throws Exception {
        List<AuditRecord> logs = new ArrayList<>();
        RbacHandlerInterceptor interceptor = newInterceptor(logs, true);

        MockHttpServletRequest guardRequest = new MockHttpServletRequest("GET", "/api/attendance");
        guardRequest.setParameter("employeeId", "E0002");
        guardRequest.addHeader(RbacHttpHeaders.ACTOR_ID, "G01");
        guardRequest.addHeader(RbacHttpHeaders.ACTOR_ROLE, "GUARD");
        assertTrue(interceptor.preHandle(guardRequest, new MockHttpServletResponse(), new Object()));

        MockHttpServletRequest healthRequest = new MockHttpServletRequest("GET", "/actuator/health");
        assertTrue(interceptor.preHandle(healthRequest, new MockHttpServletResponse(), new Object()));
    }

    @Test
    void disabledInterceptorAllowsRequestsWithoutHeaders() throws Exception {
        List<AuditRecord> logs = new ArrayList<>();
        RbacHandlerInterceptor interceptor = newInterceptor(logs, false);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/audit");
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
        assertTrue(logs.isEmpty());
    }

    private static RbacHandlerInterceptor newInterceptor(List<AuditRecord> logs, boolean enabled) {
        DefaultRbacAuthorizer authorizer = new DefaultRbacAuthorizer(logs::add, FIXED_CLOCK);
        return new RbacHandlerInterceptor(authorizer, logs::add, FIXED_CLOCK, RULES, enabled);
    }
}
