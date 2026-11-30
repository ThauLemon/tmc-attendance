package com.tmc.attendance.kiosk;

import com.tmc.attendance.audit.rbac.Permission;
import com.tmc.attendance.audit.rbac.RbacInterceptor;
import com.tmc.attendance.audit.rbac.RequiresPermission;
import com.tmc.attendance.contracts.AttendanceEvent;
import com.tmc.attendance.contracts.AttendanceStatus;
import com.tmc.attendance.contracts.AuditRecord;
import com.tmc.attendance.contracts.IAttendanceStore;
import com.tmc.attendance.contracts.IAuditWriter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Đối soát cho bảo vệ (ADR-10). Giao dịch PENDING_VERIFICATION mà turnstile không trả lời được thì bảo vệ
 * xem camera/cổng rồi kết luận CONFIRMED hoặc FAILED. Kết luận được đồng bộ lên trung tâm như bản ghi thường.
 */
@RestController
@RequestMapping("/api/verification")
public class VerificationController {

    private final IAttendanceStore store;
    private final IAuditWriter audit;
    private final Clock clock;

    public VerificationController(IAttendanceStore store, IAuditWriter audit, Clock clock) {
        this.store = store;
        this.audit = audit;
        this.clock = clock;
    }

    @GetMapping
    @RequiresPermission(Permission.RESOLVE_GATE_VERIFICATION)
    public List<AttendanceEvent> pending() {
        return store.findByStatus(AttendanceStatus.PENDING_VERIFICATION);
    }

    @PostMapping("/{transactionId}/resolve")
    @RequiresPermission(Permission.RESOLVE_GATE_VERIFICATION)
    public AttendanceEvent resolve(@PathVariable("transactionId") String transactionId,
                                   @RequestParam("result") AttendanceStatus result, HttpServletRequest request) {
        if (result != AttendanceStatus.CONFIRMED && result != AttendanceStatus.FAILED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kết luận chỉ có thể là CONFIRMED hoặc FAILED");
        }
        AttendanceEvent event = store.findByStatus(AttendanceStatus.PENDING_VERIFICATION).stream()
                .filter(e -> e.transactionId().equals(transactionId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Không có giao dịch chờ xác minh " + transactionId));
        store.updateStatus(transactionId, result);
        audit.write(new AuditRecord(clock.instant(), RbacInterceptor.principal(request).subject(),
                "GATE_VERIFICATION_" + result, transactionId, "employee=" + event.employeeId()));
        return event.withStatus(result);
    }
}
