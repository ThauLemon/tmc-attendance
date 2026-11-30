package com.tmc.attendance.audit;

import com.tmc.attendance.contracts.AuditRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Đọc nhật ký kiểm toán từ bảng {@code audit_log} (chỉ dùng câu lệnh {@code SELECT}).
 * Khi chạy trên PostgreSQL có thể cấu hình với DB role {@code audit_reader} chỉ có quyền {@code SELECT}.
 */
public class JdbcAuditReader implements IAuditReader {

    public static final int MAX_LIMIT = 500;

    private final JdbcTemplate jdbc;

    public JdbcAuditReader(JdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbcTemplate không được null");
    }

    @Override
    public List<AuditRecord> findRecent(int limit) {
        int safeLimit = sanitizeLimit(limit);
        return jdbc.query("""
                SELECT occurred_at, actor, action, target, detail
                FROM audit_log
                ORDER BY occurred_at DESC, id DESC
                LIMIT ?
                """, JdbcAuditReader::mapRow, safeLimit);
    }

    @Override
    public List<AuditRecord> findByActor(String actor, int limit) {
        if (actor == null || actor.isBlank()) {
            throw new IllegalArgumentException("actor không được rỗng");
        }
        int safeLimit = sanitizeLimit(limit);
        return jdbc.query("""
                SELECT occurred_at, actor, action, target, detail
                FROM audit_log
                WHERE actor = ?
                ORDER BY occurred_at DESC, id DESC
                LIMIT ?
                """, JdbcAuditReader::mapRow, actor.trim(), safeLimit);
    }

    @Override
    public List<AuditRecord> findByAction(String action, int limit) {
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("action không được rỗng");
        }
        int safeLimit = sanitizeLimit(limit);
        return jdbc.query("""
                SELECT occurred_at, actor, action, target, detail
                FROM audit_log
                WHERE action = ?
                ORDER BY occurred_at DESC, id DESC
                LIMIT ?
                """, JdbcAuditReader::mapRow, action.trim(), safeLimit);
    }

    private static int sanitizeLimit(int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit phải lớn hơn 0");
        }
        return Math.min(limit, MAX_LIMIT);
    }

    private static AuditRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp ts = rs.getTimestamp("occurred_at");
        return new AuditRecord(
                ts == null ? null : ts.toInstant(),
                rs.getString("actor"),
                rs.getString("action"),
                rs.getString("target"),
                rs.getString("detail"));
    }
}
