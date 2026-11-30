package com.tmc.attendance.kiosk.qr;

import java.time.Clock;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;

/**
 * Nonce đã dùng, lưu trong SQLite (khóa chính nên INSERT OR IGNORE là nguyên tử, kể cả sau khi kiosk khởi động lại).
 * Token chỉ sống ttl + clockSkew giây, nên nonce cũ hơn vài phút được xóa định kỳ.
 */
@Repository
public class SqliteNonceRegistry implements INonceRegistry {

    private static final long RETENTION_SECONDS = 300;

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public SqliteNonceRegistry(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public boolean markUsed(String nonce, String deviceId, Instant now) {
        return jdbc.update("INSERT OR IGNORE INTO used_nonce (nonce, device_id, used_at) VALUES (?, ?, ?)",
                nonce, deviceId, now.getEpochSecond()) == 1;
    }

    @Scheduled(fixedDelay = 60_000)
    public void purgeExpired() {
        jdbc.update("DELETE FROM used_nonce WHERE used_at < ?", clock.instant().getEpochSecond() - RETENTION_SECONDS);
    }
}
