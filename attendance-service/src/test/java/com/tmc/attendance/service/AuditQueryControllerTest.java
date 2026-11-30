package com.tmc.attendance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tmc.attendance.audit.IAuditReader;
import com.tmc.attendance.audit.rbac.ActorPrincipal;
import com.tmc.attendance.audit.rbac.RbacHttpHeaders;
import com.tmc.attendance.audit.rbac.Role;
import com.tmc.attendance.contracts.AuditRecord;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

/** Unit test cho AuditQueryController bằng fake IAuditReader và IAuditWriter (DIP). */
class AuditQueryControllerTest {

    private static final Instant NOW = Instant.parse("2026-11-30T11:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void queriesAuditLogsAndRecordsAuditQueryEvent() {
        AuditRecord sample = new AuditRecord(NOW, "E0001", "RBAC_DENIED", "GET /api/audit", "denied");
        IAuditReader reader = new IAuditReader() {
            @Override
            public List<AuditRecord> findRecent(int limit) {
                return List.of(sample);
            }

            @Override
            public List<AuditRecord> findByActor(String actor, int limit) {
                return List.of(sample);
            }

            @Override
            public List<AuditRecord> findByAction(String action, int limit) {
                return List.of(sample);
            }
        };

        List<AuditRecord> written = new ArrayList<>();
        AuditQueryController controller = new AuditQueryController(reader, written::add, CLOCK);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/audit");
        request.setAttribute(RbacHttpHeaders.ACTOR_ATTR, new ActorPrincipal("HR01", Role.HR));

        List<AuditRecord> result = controller.query(null, null, 20, request);

        assertEquals(1, result.size());
        assertEquals("RBAC_DENIED", result.get(0).action());
        assertEquals(1, written.size());
        assertEquals("HR01", written.get(0).actor());
        assertEquals("AUDIT_LOG_QUERIED", written.get(0).action());
    }
}
