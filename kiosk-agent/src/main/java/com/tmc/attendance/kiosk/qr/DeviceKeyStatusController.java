package com.tmc.attendance.kiosk.qr;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Xem và kích hoạt đồng bộ danh sách khóa thiết bị (dùng khi demo và trong load test). */
@RestController
@RequestMapping("/api/device-keys")
public class DeviceKeyStatusController {

    private final IDeviceKeyDirectory directory;
    private final DeviceKeySyncJob syncJob;

    public DeviceKeyStatusController(IDeviceKeyDirectory directory, DeviceKeySyncJob syncJob) {
        this.directory = directory;
        this.syncJob = syncJob;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("deviceCount", directory.size());
        body.put("lastSyncedAt", directory.lastSyncedAt().map(Object::toString).orElse("never"));
        return body;
    }

    @PostMapping("/refresh")
    public Map<String, Object> refresh() {
        boolean ok = syncJob.syncNow();
        Map<String, Object> body = status();
        body.put("refreshed", ok);
        return body;
    }
}
