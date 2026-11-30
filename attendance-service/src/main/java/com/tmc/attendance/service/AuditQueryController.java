package com.tmc.attendance.service;

import com.tmc.attendance.audit.IAuditReader;
import com.tmc.attendance.audit.rbac.ActorPrincipal;
import com.tmc.attendance.audit.rbac.RbacHttpHeaders;
import com.tmc.attendance.contracts.AuditRecord;
import com.tmc.attendance.contracts.IAuditWriter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API chỉ đọc nhật ký kiểm toán dành cho vai trò {@code HR} và {@code ADMIN} (bảo vệ bởi RBAC).
 *
 * <p>Chỉ phơi bày {@code GET} và chỉ phụ thuộc {@link IAuditReader} / {@link IAuditWriter} (ISP, DIP).
 */
@RestController
@RequestMapping("/api/audit")
public class AuditQueryController {

    private final IAuditReader reader;
    private final IAuditWriter writer;
    private final Clock clock;

    public AuditQueryController(IAuditReader reader, IAuditWriter writer, Clock clock) {
        this.reader = reader;
        this.writer = writer;
        this.clock = clock;
    }

    @GetMapping
    public List<AuditRecord> query(
            @RequestParam(value = "actor", required = false) String actor,
            @RequestParam(value = "action", required = false) String action,
            @RequestParam(value = "limit", defaultValue = "50") int limit,
            HttpServletRequest request) {
        ActorPrincipal principal = (ActorPrincipal) request.getAttribute(RbacHttpHeaders.ACTOR_ATTR);
        String caller = principal == null ? "system" : principal.actorId();
        writer.write(new AuditRecord(
                clock.instant(),
                caller,
                "AUDIT_LOG_QUERIED",
                "/api/audit",
                "actorFilter=" + actor + ", actionFilter=" + action + ", limit=" + limit));

        if (actor != null && !actor.isBlank()) {
            return reader.findByActor(actor, limit);
        }
        if (action != null && !action.isBlank()) {
            return reader.findByAction(action, limit);
        }
        return reader.findRecent(limit);
    }
}
