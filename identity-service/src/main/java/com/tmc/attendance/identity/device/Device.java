package com.tmc.attendance.identity.device;

import java.time.Instant;

/** Một điện thoại đã đăng ký. Khóa riêng nằm trên điện thoại (non-extractable), server chỉ giữ khóa công khai. */
public record Device(
        String deviceId,
        String employeeId,
        String deviceName,
        String publicKeySpkiBase64,
        DeviceStatus status,
        Instant registeredAt,
        Instant revokedAt) {

    public boolean active() {
        return status == DeviceStatus.ACTIVE;
    }
}
