package com.tmc.attendance.identity.audit;

import com.tmc.attendance.audit.rbac.Permission;
import com.tmc.attendance.audit.rbac.RequiresPermission;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Đọc nhật ký kiểm toán (chỉ ADMIN). Tách khỏi JdbcAuditWriter: bên ghi không cần quyền đọc và ngược lại (ISP). */
@RestController
@RequestMapping("/api/audit")
public class AuditLogController {

    private final JdbcTemplate jdbc;

    public AuditLogController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    @RequiresPermission(Permission.VIEW_AUDIT_LOG)
    public List<Map<String, Object>> recent(@RequestParam(name = "limit", defaultValue = "100") int limit) {
        int bounded = Math.max(1, Math.min(limit, 1000));
        return jdbc.queryForList("""
                SELECT id, occurred_at, actor, action, target, detail
                FROM identity.audit_log ORDER BY id DESC LIMIT ?
                """, bounded);
    }
}
