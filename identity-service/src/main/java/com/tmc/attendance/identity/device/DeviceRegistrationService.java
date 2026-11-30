package com.tmc.attendance.identity.device;

import com.tmc.attendance.contracts.AuditRecord;
import com.tmc.attendance.contracts.DeviceKey;
import com.tmc.attendance.contracts.IAuditWriter;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Đăng ký và thu hồi thiết bị (ADR-08).
 *
 * <ul>
 *   <li>Mỗi nhân viên chỉ có một thiết bị ACTIVE: đăng ký máy mới thì máy cũ bị thu hồi.
 *       Nhờ vậy không thể cài cùng một tài khoản lên nhiều điện thoại để cho mượn QR.</li>
 *   <li>Kiosk chỉ nhận khóa của thiết bị ACTIVE; thiết bị bị thu hồi biến mất ở lần đồng bộ kế tiếp.</li>
 *   <li>Mọi thay đổi đều ghi audit.</li>
 * </ul>
 */
@Service
public class DeviceRegistrationService {

    private static final int MAX_DEVICE_NAME = 200;

    private final IDeviceRepository devices;
    private final IAuditWriter audit;
    private final Clock clock;

    public DeviceRegistrationService(IDeviceRepository devices, IAuditWriter audit, Clock clock) {
        this.devices = devices;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public Device register(String employeeId, String publicKeySpkiBase64, String deviceName) {
        DevicePublicKeys.parseP256(publicKeySpkiBase64);
        Instant now = clock.instant();

        for (Device old : devices.findByEmployee(employeeId)) {
            if (old.active() && devices.revoke(old.deviceId(), now)) {
                audit.write(new AuditRecord(now, employeeId, "DEVICE_REVOKED", old.deviceId(),
                        "Thay bằng thiết bị mới"));
            }
        }

        Device device = new Device(UUID.randomUUID().toString(), employeeId, sanitizeName(deviceName),
                publicKeySpkiBase64.trim(), DeviceStatus.ACTIVE, now, null);
        devices.save(device);
        audit.write(new AuditRecord(now, employeeId, "DEVICE_REGISTERED", device.deviceId(), device.deviceName()));
        return device;
    }

    @Transactional
    public void revoke(String actor, String deviceId, String reason) {
        Device device = devices.findById(deviceId)
                .orElseThrow(() -> new NoSuchElementException("Không có thiết bị " + deviceId));
        Instant now = clock.instant();
        if (devices.revoke(device.deviceId(), now)) {
            audit.write(new AuditRecord(now, actor, "DEVICE_REVOKED", deviceId,
                    "employee=" + device.employeeId() + (reason == null || reason.isBlank() ? "" : "; " + reason)));
        }
    }

    public List<Device> devicesOf(String employeeId) {
        return devices.findByEmployee(employeeId);
    }

    /** Danh sách khóa hợp lệ kiosk tải về. Khoảng 1.400 khóa × ~91 byte ≈ 130 KB. */
    public List<DeviceKey> activeDeviceKeys() {
        return devices.findActive().stream()
                .map(d -> new DeviceKey(d.deviceId(), d.employeeId(), d.publicKeySpkiBase64(), false))
                .toList();
    }

    private static String sanitizeName(String name) {
        if (name == null || name.isBlank()) {
            return "Điện thoại";
        }
        String trimmed = name.trim();
        return trimmed.length() > MAX_DEVICE_NAME ? trimmed.substring(0, MAX_DEVICE_NAME) : trimmed;
    }
}
