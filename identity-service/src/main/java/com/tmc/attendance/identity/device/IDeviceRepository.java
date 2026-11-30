package com.tmc.attendance.identity.device;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Lưu trữ thiết bị. Cài đặt: JdbcDeviceRepository (PostgreSQL); test dùng bản trong bộ nhớ. */
public interface IDeviceRepository {

    void save(Device device);

    Optional<Device> findById(String deviceId);

    List<Device> findByEmployee(String employeeId);

    List<Device> findActive();

    /** @return true nếu thiết bị đang ACTIVE và vừa được chuyển sang REVOKED. */
    boolean revoke(String deviceId, Instant revokedAt);
}
