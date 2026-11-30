package com.tmc.attendance.audit.rbac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tmc.attendance.contracts.AuditRecord;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

class RbacInterceptorTest {

    private static final Instant NOW = Instant.parse("2026-11-30T08:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final HmacAccessTokenService tokens = new HmacAccessTokenService("test-secret-at-least-16");
    private final List<AuditRecord> audit = new ArrayList<>();
    private final RbacInterceptor interceptor =
            new RbacInterceptor(tokens, RbacPolicy.defaultPolicy(), audit::add, CLOCK);

    static class SampleController {
        @RequiresPermission(Permission.REVOKE_DEVICE)
        public void revoke() {
        }

        public void open() {
        }
    }

    @Test
    void allowsRoleWithPermissionAndAudits() throws Exception {
        MockHttpServletRequest request = request(token("guard01", Role.SECURITY));
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, handler("revoke")));
        assertEquals("guard01", RbacInterceptor.principal(request).subject());
        assertEquals("REVOKE_DEVICE", audit.get(0).action());
    }

    @Test
    void forbidsRoleWithoutPermissionAndAuditsDenial() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request(token("E0001", Role.EMPLOYEE)), response, handler("revoke")));
        assertEquals(403, response.getStatus());
        assertEquals("DENIED_REVOKE_DEVICE", audit.get(0).action());
    }

    @Test
    void rejectsMissingTokenWith401() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request(null), response, handler("revoke")));
        assertEquals(401, response.getStatus());
        assertEquals("anonymous", audit.get(0).actor());
    }

    @Test
    void handlersWithoutAnnotationArePublic() throws Exception {
        assertTrue(interceptor.preHandle(request(null), new MockHttpServletResponse(), handler("open")));
        assertTrue(audit.isEmpty());
    }

    private String token(String subject, Role role) {
        return tokens.issue(new AuthPrincipal(subject, role), NOW, Duration.ofHours(1));
    }

    private static MockHttpServletRequest request(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/devices/d1/revoke");
        if (token != null) {
            request.addHeader("Authorization", "Bearer " + token);
        }
        return request;
    }

    private static HandlerMethod handler(String name) throws NoSuchMethodException {
        return new HandlerMethod(new SampleController(), SampleController.class.getMethod(name));
    }
}
