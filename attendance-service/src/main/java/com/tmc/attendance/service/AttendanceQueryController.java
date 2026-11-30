package com.tmc.attendance.service;

import com.tmc.attendance.audit.rbac.Permission;
import com.tmc.attendance.audit.rbac.RequiresPermission;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API tra cứu. Dữ liệu chấm công là dữ liệu cá nhân, nên mọi API trả bản ghi đều cần quyền và được ghi audit
 * (RbacInterceptor). Riêng /count chỉ trả con số tổng, không có dữ liệu cá nhân, để demo đếm bản ghi.
 */
@RestController
@RequestMapping("/api/attendance")
public class AttendanceQueryController {

    private final AttendanceRecordRepository repository;

    public AttendanceQueryController(AttendanceRecordRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    @RequiresPermission(Permission.VIEW_ATTENDANCE)
    public List<Map<String, Object>> byEmployee(@RequestParam("employeeId") String employeeId) {
        return repository.findByEmployee(employeeId);
    }

    /** Tổng số bản ghi và số bản ghi bị gắn cờ, dùng trong demo mất WAN / QR dùng lặp. */
    @GetMapping("/count")
    public Map<String, Long> count() {
        return Map.of(
                "total", repository.count(),
                "flagged", repository.countFlagged());
    }

    /** Danh sách bản ghi bất thường (ví dụ quét cùng QR ở 2 kiosk khi mất WAN). */
    @GetMapping("/flagged")
    @RequiresPermission(Permission.VIEW_ANOMALIES)
    public List<Map<String, Object>> flagged() {
        return repository.findFlagged();
    }

    /** Danh sách bản ghi chờ xác minh turnstile (ADR-10). */
    @GetMapping("/pending-verification")
    @RequiresPermission(Permission.VIEW_ANOMALIES)
    public List<Map<String, Object>> pendingVerification() {
        return repository.findByStatus("PENDING_VERIFICATION");
    }
}
