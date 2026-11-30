package com.tmc.attendance.identity.device;

import com.tmc.attendance.audit.rbac.Permission;
import com.tmc.attendance.audit.rbac.RequiresPermission;
import com.tmc.attendance.contracts.DeviceKey;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Kiosk gọi API này định kỳ để lấy danh sách khóa thiết bị hợp lệ (ADR-08).
 * Trong thiết kế, Site Edge Node (ADR-09) là bên tải danh sách này rồi phát lại trong LAN nhà máy;
 * ở M2, kiosk gọi trực tiếp.
 */
@RestController
@RequestMapping("/api/device-keys")
public class DeviceKeyController {

    private final DeviceRegistrationService service;

    public DeviceKeyController(DeviceRegistrationService service) {
        this.service = service;
    }

    @GetMapping
    @RequiresPermission(Permission.READ_DEVICE_KEYS)
    public List<DeviceKey> activeDeviceKeys() {
        return service.activeDeviceKeys();
    }
}
