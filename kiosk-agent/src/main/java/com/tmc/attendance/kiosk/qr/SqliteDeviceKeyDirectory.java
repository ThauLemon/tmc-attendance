package com.tmc.attendance.kiosk.qr;

import com.tmc.attendance.contracts.DeviceKey;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Danh sách khóa thiết bị tại kiosk: giữ trong bộ nhớ để tra nhanh, ghi xuống SQLite để kiosk khởi động lại
 * khi đang mất WAN vẫn kiểm được QR.
 */
@Repository
public class SqliteDeviceKeyDirectory implements IDeviceKeyDirectory {

    private static final Logger log = LoggerFactory.getLogger(SqliteDeviceKeyDirectory.class);
    private static final String LAST_SYNC_KEY = "device_keys_synced_at";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private volatile Map<String, TrustedDeviceKey> keys;
    private volatile Instant lastSyncedAt;

    public SqliteDeviceKeyDirectory(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    @Override
    public Optional<TrustedDeviceKey> find(String deviceId) {
        return Optional.ofNullable(loaded().get(deviceId));
    }

    @Override
    public Optional<Instant> lastSyncedAt() {
        loaded();
        return Optional.ofNullable(lastSyncedAt);
    }

    @Override
    public int size() {
        return loaded().size();
    }

    /** Thay toàn bộ danh sách bằng bản mới tải về. Thiết bị bị thu hồi không còn trong bản mới. */
    public void replaceAll(List<DeviceKey> fresh, Instant syncedAt) {
        Map<String, TrustedDeviceKey> parsed = new HashMap<>();
        for (DeviceKey key : fresh) {
            if (key.revoked()) {
                continue;
            }
            try {
                parsed.put(key.deviceId(), TrustedDeviceKey.from(key));
            } catch (IllegalArgumentException e) {
                log.warn("Bỏ qua khóa không hợp lệ của thiết bị {}", key.deviceId());
            }
        }
        tx.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM device_key");
            jdbc.batchUpdate("INSERT INTO device_key (device_id, employee_id, public_key_spki) VALUES (?, ?, ?)",
                    fresh.stream().filter(k -> parsed.containsKey(k.deviceId()))
                            .map(k -> new Object[] {k.deviceId(), k.employeeId(), k.publicKeySpkiBase64()})
                            .toList());
            jdbc.update("INSERT OR REPLACE INTO kiosk_state (key, value) VALUES (?, ?)",
                    LAST_SYNC_KEY, syncedAt.toString());
        });
        this.keys = Map.copyOf(parsed);
        this.lastSyncedAt = syncedAt;
    }

    private Map<String, TrustedDeviceKey> loaded() {
        Map<String, TrustedDeviceKey> current = keys;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (keys == null) {
                Map<String, TrustedDeviceKey> fromDb = new HashMap<>();
                jdbc.query("SELECT device_id, employee_id, public_key_spki FROM device_key", rs -> {
                    DeviceKey k = new DeviceKey(rs.getString(1), rs.getString(2), rs.getString(3), false);
                    try {
                        fromDb.put(k.deviceId(), TrustedDeviceKey.from(k));
                    } catch (IllegalArgumentException ignored) {
                        // khóa hỏng trong DB: bỏ qua, lần đồng bộ sau sẽ ghi đè
                    }
                });
                lastSyncedAt = jdbc.query("SELECT value FROM kiosk_state WHERE key = ?",
                        (rs, i) -> Instant.parse(rs.getString(1)), LAST_SYNC_KEY).stream().findFirst().orElse(null);
                keys = Map.copyOf(fromDb);
            }
            return keys;
        }
    }
}
