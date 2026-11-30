package com.tmc.attendance.kiosk.qr;

import com.tmc.attendance.contracts.Direction;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Lấy chiều của lượt qua cổng gần nhất (bỏ qua lượt cổng báo lỗi FAILED, vì người đó chưa đi qua). */
@Repository
public class SqlitePresenceTracker implements IPresenceTracker {

    private final JdbcTemplate jdbc;

    public SqlitePresenceTracker(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Direction> lastDirection(String employeeId) {
        return jdbc.query("""
                SELECT direction FROM attendance_event
                WHERE employee_id = ? AND status <> 'FAILED'
                ORDER BY scanned_at DESC
                LIMIT 1
                """, (rs, i) -> Direction.valueOf(rs.getString(1)), employeeId).stream().findFirst();
    }
}
