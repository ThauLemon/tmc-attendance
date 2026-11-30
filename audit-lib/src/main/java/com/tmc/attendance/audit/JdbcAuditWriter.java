package com.tmc.attendance.audit;

import com.tmc.attendance.contracts.AuditRecord;
import com.tmc.attendance.contracts.IAuditWriter;
import java.sql.Timestamp;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Ghi {@code audit_log} bằng JDBC theo mô hình chỉ ghi thêm (append-only).
 *
 * <p>Cài đặt {@link IAuditWriter} (ISP): chỉ phơi bày duy nhất thao tác {@code INSERT},
 * hoàn toàn không có {@code UPDATE} hay {@code DELETE}. Khi chạy trên PostgreSQL, nên gắn với
 * DB role chỉ có quyền {@code INSERT} trên bảng {@code audit_log} (xem {@code infra/postgres-init/01-audit-rbac.sql}).
 */
public class JdbcAuditWriter implements IAuditWriter {

    private static final String INSERT_SQL =
            "INSERT INTO audit_log (occurred_at, actor, action, target, detail) VALUES (?, ?, ?, ?, ?)";

    private final JdbcTemplate jdbc;

    public JdbcAuditWriter(JdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbcTemplate không được null");
    }

    @Override
    public void write(AuditRecord record) {
        Objects.requireNonNull(record, "AuditRecord không được null");
        Objects.requireNonNull(record.occurredAt(), "occurredAt không được null");
        if (record.actor() == null || record.actor().isBlank()) {
            throw new IllegalArgumentException("actor không được rỗng");
        }
        if (record.action() == null || record.action().isBlank()) {
            throw new IllegalArgumentException("action không được rỗng");
        }

        jdbc.update(INSERT_SQL,
                Timestamp.from(record.occurredAt()),
                record.actor().trim(),
                record.action().trim(),
                record.target(),
                record.detail());
    }
}
