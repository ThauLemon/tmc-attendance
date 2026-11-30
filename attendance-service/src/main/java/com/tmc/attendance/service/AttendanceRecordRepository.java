package com.tmc.attendance.service;

import com.tmc.attendance.contracts.AttendanceEvent;
import com.tmc.attendance.contracts.AttendanceStatus;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AttendanceRecordRepository {

    private final JdbcTemplate jdbc;

    public AttendanceRecordRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Ghi idempotent theo transaction_id: message gửi lặp (kiosk gửi lại sau khi mất ack) không tạo bản ghi trùng.
     *
     * @return true nếu là bản ghi mới, false nếu đã có
     */
    public boolean insertIfAbsent(AttendanceEvent e) {
        int inserted = jdbc.update("""
                INSERT INTO attendance.attendance_record
                    (transaction_id, employee_id, device_id, kiosk_id, site_id, direction, scanned_at, status, nonce)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (transaction_id) DO NOTHING
                """,
                e.transactionId(), e.employeeId(), e.deviceId(), e.kioskId(), e.siteId(), e.direction().name(),
                Timestamp.from(e.scannedAt()), e.status().name(), e.nonce());
        return inserted == 1;
    }

    /**
     * Áp kết luận đối soát (ADR-10): chỉ đổi bản ghi đang PENDING_VERIFICATION sang CONFIRMED hoặc FAILED.
     * Bản ghi đã có kết luận thì giữ nguyên, nên message gửi lặp không làm sai dữ liệu (idempotent).
     */
    public boolean resolvePendingVerification(String transactionId, AttendanceStatus status) {
        if (status != AttendanceStatus.CONFIRMED && status != AttendanceStatus.FAILED) {
            return false;
        }
        return jdbc.update("""
                UPDATE attendance.attendance_record SET status = ?
                WHERE transaction_id = ? AND status = 'PENDING_VERIFICATION'
                """, status.name(), transactionId) == 1;
    }

    /** Kiểm tra có giao dịch khác đã dùng cùng nonce (ví dụ quét cùng QR ở 2 kiosk khi mất WAN). */
    public boolean existsOtherWithSameNonce(String nonce, String transactionId) {
        Boolean exists = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM attendance.attendance_record
                    WHERE nonce = ? AND transaction_id <> ?
                )
                """, Boolean.class, nonce, transactionId);
        return Boolean.TRUE.equals(exists);
    }

    /** Gắn cờ các giao dịch dùng chung nonce để bảo vệ/HR hậu kiểm (ADR-09). */
    public int flagByNonce(String nonce, String reason) {
        return jdbc.update("""
                UPDATE attendance.attendance_record
                SET flagged = TRUE, flag_reason = ?
                WHERE nonce = ? AND flagged = FALSE
                """, reason, nonce);
    }

    public List<Map<String, Object>> findByEmployee(String employeeId) {
        return jdbc.queryForList("""
                SELECT transaction_id, employee_id, kiosk_id, site_id, direction, scanned_at, status,
                       flagged, flag_reason, received_at
                FROM attendance.attendance_record
                WHERE employee_id = ?
                ORDER BY scanned_at DESC
                LIMIT 100
                """, employeeId);
    }

    public List<Map<String, Object>> findFlagged() {
        return jdbc.queryForList("""
                SELECT transaction_id, employee_id, device_id, kiosk_id, site_id, direction, scanned_at, status,
                       nonce, flagged, flag_reason, received_at
                FROM attendance.attendance_record
                WHERE flagged = TRUE
                ORDER BY received_at DESC
                LIMIT 100
                """);
    }

    public List<Map<String, Object>> findByStatus(String status) {
        return jdbc.queryForList("""
                SELECT transaction_id, employee_id, kiosk_id, site_id, direction, scanned_at, status,
                       flagged, flag_reason, received_at
                FROM attendance.attendance_record
                WHERE status = ?
                ORDER BY scanned_at DESC
                LIMIT 100
                """, status);
    }

    public long count() {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM attendance.attendance_record", Long.class);
        return total == null ? 0 : total;
    }

    public long countFlagged() {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM attendance.attendance_record WHERE flagged = TRUE", Long.class);
        return total == null ? 0 : total;
    }
}
