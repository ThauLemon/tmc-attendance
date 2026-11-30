package com.tmc.attendance.identity.device;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDeviceRepository implements IDeviceRepository {

    private static final String COLUMNS =
            "device_id, employee_id, device_name, public_key_spki, status, registered_at, revoked_at";

    private final JdbcTemplate jdbc;

    public JdbcDeviceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(Device d) {
        jdbc.update("INSERT INTO identity.device (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?)",
                d.deviceId(), d.employeeId(), d.deviceName(), d.publicKeySpkiBase64(), d.status().name(),
                Timestamp.from(d.registeredAt()), d.revokedAt() == null ? null : Timestamp.from(d.revokedAt()));
    }

    @Override
    public Optional<Device> findById(String deviceId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM identity.device WHERE device_id = ?",
                JdbcDeviceRepository::map, deviceId).stream().findFirst();
    }

    @Override
    public List<Device> findByEmployee(String employeeId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM identity.device WHERE employee_id = ? ORDER BY registered_at DESC",
                JdbcDeviceRepository::map, employeeId);
    }

    @Override
    public List<Device> findActive() {
        return jdbc.query("SELECT " + COLUMNS + " FROM identity.device WHERE status = 'ACTIVE'",
                JdbcDeviceRepository::map);
    }

    @Override
    public boolean revoke(String deviceId, Instant revokedAt) {
        return jdbc.update("""
                UPDATE identity.device SET status = 'REVOKED', revoked_at = ?
                WHERE device_id = ? AND status = 'ACTIVE'
                """, Timestamp.from(revokedAt), deviceId) == 1;
    }

    private static Device map(ResultSet rs, int row) throws SQLException {
        Timestamp revoked = rs.getTimestamp("revoked_at");
        return new Device(
                rs.getString("device_id"),
                rs.getString("employee_id"),
                rs.getString("device_name"),
                rs.getString("public_key_spki"),
                DeviceStatus.valueOf(rs.getString("status")),
                rs.getTimestamp("registered_at").toInstant(),
                revoked == null ? null : revoked.toInstant());
    }
}
