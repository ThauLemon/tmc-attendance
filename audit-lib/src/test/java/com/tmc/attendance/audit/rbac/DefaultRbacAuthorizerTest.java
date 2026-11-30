package com.tmc.attendance.audit.rbac;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tmc.attendance.contracts.AuditRecord;
import com.tmc.attendance.contracts.IAuditWriter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit test cho DefaultRbacAuthorizer và RbacPolicy (DIP, OCP, kiểm toán RBAC_DENIED). */
class DefaultRbacAuthorizerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-30T09:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void defaultPolicyEnforcesLeastPrivilegeMatrix() {
        List<AuditRecord> logs = new ArrayList<>();
        DefaultRbacAuthorizer authorizer = new DefaultRbacAuthorizer(logs::add, FIXED_CLOCK);

        assertTrue(authorizer.isAllowed(Role.EMPLOYEE, Permission.ATTENDANCE_READ_SELF));
        assertFalse(authorizer.isAllowed(Role.EMPLOYEE, Permission.ATTENDANCE_READ_ALL));
        assertFalse(authorizer.isAllowed(Role.EMPLOYEE, Permission.AUDIT_READ));
        assertFalse(authorizer.isAllowed(Role.EMPLOYEE, Permission.DEVICE_REVOKE));

        assertTrue(authorizer.isAllowed(Role.GUARD, Permission.ATTENDANCE_REVIEW_FLAGGED));
        assertFalse(authorizer.isAllowed(Role.GUARD, Permission.AUDIT_READ));

        assertTrue(authorizer.isAllowed(Role.HR, Permission.AUDIT_READ));
        assertTrue(authorizer.isAllowed(Role.HR, Permission.DEVICE_REVOKE));
        assertFalse(authorizer.isAllowed(Role.HR, Permission.SIMULATOR_CONTROL));

        assertTrue(authorizer.isAllowed(Role.ADMIN, Permission.SIMULATOR_CONTROL));
        assertTrue(authorizer.isAllowed(Role.KIOSK_AGENT, Permission.KIOSK_SCAN));
        assertFalse(authorizer.isAllowed(Role.KIOSK_AGENT, Permission.ATTENDANCE_READ_ALL));
    }

    @Test
    void deniedAccessThrowsAndWritesImmutableAuditRecord() {
        List<AuditRecord> logs = new ArrayList<>();
        IAuditWriter auditWriter = logs::add;
        DefaultRbacAuthorizer authorizer = new DefaultRbacAuthorizer(auditWriter, FIXED_CLOCK);

        ActorPrincipal employee = new ActorPrincipal("E0001", Role.EMPLOYEE);
        RbacAccessDeniedException ex = assertThrows(
                RbacAccessDeniedException.class,
                () -> authorizer.authorize(employee, Permission.AUDIT_READ, "GET /api/audit"));

        assertEquals("E0001", ex.getActorId());
        assertEquals(Role.EMPLOYEE, ex.getRole());
        assertEquals(Permission.AUDIT_READ, ex.getRequiredPermission());

        assertEquals(1, logs.size());
        AuditRecord record = logs.get(0);
        assertEquals(FIXED_NOW, record.occurredAt());
        assertEquals("E0001", record.actor());
        assertEquals(DefaultRbacAuthorizer.ACTION_RBAC_DENIED, record.action());
        assertEquals("GET /api/audit", record.target());
    }

    @Test
    void authorizeAndAuditRecordsSensitiveActionOnlyWhenPermitted() {
        List<AuditRecord> logs = new ArrayList<>();
        DefaultRbacAuthorizer authorizer = new DefaultRbacAuthorizer(logs::add, FIXED_CLOCK);

        ActorPrincipal hr = new ActorPrincipal("HR01", Role.HR);
        assertDoesNotThrow(() -> authorizer.authorizeAndAudit(
                hr, Permission.DEVICE_REVOKE, "DEVICE_REVOKE", "dev-09", "employee lost phone"));

        assertEquals(1, logs.size());
        assertEquals("DEVICE_REVOKE", logs.get(0).action());
        assertEquals("HR01", logs.get(0).actor());
        assertEquals("dev-09", logs.get(0).target());
    }

    @Test
    void supportsCustomPolicyWithoutModifyingAuthorizerOcp() {
        RbacPolicy customPolicy = new RbacPolicy(Map.of(
                Role.GUARD, EnumSet.of(Permission.AUDIT_READ)));
        List<AuditRecord> logs = new ArrayList<>();
        DefaultRbacAuthorizer authorizer = new DefaultRbacAuthorizer(customPolicy, logs::add, FIXED_CLOCK);

        assertTrue(authorizer.isAllowed(Role.GUARD, Permission.AUDIT_READ));
        assertFalse(authorizer.isAllowed(Role.ADMIN, Permission.AUDIT_READ));
    }
}
