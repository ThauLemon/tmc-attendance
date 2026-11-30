package com.tmc.attendance.audit.rbac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class HmacAccessTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T08:00:00Z");
    private final HmacAccessTokenService service = new HmacAccessTokenService("test-secret-at-least-16");

    @Test
    void issuedTokenVerifiesToSamePrincipal() {
        String token = service.issue(new AuthPrincipal("E0001", Role.EMPLOYEE), NOW, Duration.ofHours(1));

        AuthPrincipal principal = service.verify(token, NOW.plusSeconds(60)).orElseThrow();

        assertEquals("E0001", principal.subject());
        assertEquals(Role.EMPLOYEE, principal.role());
    }

    @Test
    void expiredTokenIsRejected() {
        String token = service.issue(new AuthPrincipal("E0001", Role.EMPLOYEE), NOW, Duration.ofMinutes(5));

        assertTrue(service.verify(token, NOW.plus(Duration.ofMinutes(5))).isEmpty());
    }

    @Test
    void tamperedRoleIsRejected() {
        String token = service.issue(new AuthPrincipal("E0001", Role.EMPLOYEE), NOW, Duration.ofHours(1));
        String forgedPayload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("v1|E0001|ADMIN|9999999999".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String forged = forgedPayload + token.substring(token.indexOf('.'));

        assertTrue(service.verify(forged, NOW).isEmpty());
    }

    @Test
    void tokenFromAnotherSecretIsRejected() {
        String token = new HmacAccessTokenService("another-secret-0000000")
                .issue(new AuthPrincipal("admin", Role.ADMIN), NOW, Duration.ofHours(1));

        assertTrue(service.verify(token, NOW).isEmpty());
    }

    @Test
    void garbageIsRejected() {
        assertTrue(service.verify("not-a-token", NOW).isEmpty());
        assertTrue(service.verify("a.b.c", NOW).isEmpty());
        assertTrue(service.verify(null, NOW).isEmpty());
    }
}
