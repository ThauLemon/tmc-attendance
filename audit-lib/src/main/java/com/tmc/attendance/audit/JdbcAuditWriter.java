package com.tmc.attendance.audit;

import com.tmc.attendance.contracts.AuditRecord;
import com.tmc.attendance.contracts.IAuditWriter;
import java.sql.Timestamp;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Ghi audit_log bằng JDBC. Lớp này chỉ có INSERT: không có update hay delete (ISP, chỉ ghi thêm).
 * Đọc nhật ký là việc của lớp khác ở từng service (tách đọc và ghi).
 *
 * <p>Service nào cần audit thì tự tạo bean: {@code new JdbcAuditWriter(jdbcTemplate, "identity.audit_log")}.
 * Mỗi service dùng bảng trong schema riêng để không tranh nhau tạo bảng khi khởi động đồng thời.
 * Cấu trúc bảng xem audit-schema.sql.
 */
public class JdbcAuditWriter implements IAuditWriter {

    private static final Pattern TABLE_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");

    private final JdbcTemplate jdbc;
    private final String insertSql;

    public JdbcAuditWriter(JdbcTemplate jdbc) {
        this(jdbc, "audit_log");
    }

    public JdbcAuditWriter(JdbcTemplate jdbc, String tableName) {
        if (!TABLE_NAME.matcher(tableName).matches()) {
            throw new IllegalArgumentException("Tên bảng audit không hợp lệ: " + tableName);
        }
        this.jdbc = jdbc;
        this.insertSql = "INSERT INTO " + tableName + " (occurred_at, actor, action, target, detail) VALUES (?, ?, ?, ?, ?)";
    }

    @Override
    public void write(AuditRecord record) {
        jdbc.update(insertSql,
                Timestamp.from(record.occurredAt()),
                record.actor(),
                record.action(),
                record.target(),
                record.detail());
    }
}
