package com.tmc.attendance.identity.device;

import com.tmc.attendance.audit.rbac.AuthPrincipal;
import com.tmc.attendance.audit.rbac.Permission;
import com.tmc.attendance.audit.rbac.RbacInterceptor;
import com.tmc.attendance.audit.rbac.RequiresPermission;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API thiết bị. Quyền khai báo bằng @RequiresPermission, kiểm ở RbacInterceptor. */
@RestController
@RequestMapping("/api/devices")
public class DeviceController {

    public record RegisterRequest(String publicKeySpkiBase64, String deviceName) {
    }

    public record RevokeRequest(String reason) {
    }

    private final DeviceRegistrationService service;

    public DeviceController(DeviceRegistrationService service) {
        this.service = service;
    }

    /** Điện thoại gọi một lần lúc đăng ký (cần mạng). Sau đó QR được sinh offline. */
    @PostMapping
    @RequiresPermission(Permission.REGISTER_OWN_DEVICE)
    public Device register(@RequestBody RegisterRequest body, HttpServletRequest request) {
        AuthPrincipal me = RbacInterceptor.principal(request);
        return service.register(me.subject(), body.publicKeySpkiBase64(), body.deviceName());
    }

    @GetMapping("/me")
    @RequiresPermission(Permission.VIEW_OWN_DEVICE)
    public List<Device> myDevices(HttpServletRequest request) {
        return service.devicesOf(RbacInterceptor.principal(request).subject());
    }

    @GetMapping
    @RequiresPermission(Permission.VIEW_DEVICES)
    public List<Device> devicesOf(@RequestParam("employeeId") String employeeId) {
        return service.devicesOf(employeeId);
    }

    /** Bảo vệ hoặc quản trị thu hồi thiết bị bị mất/nghi lộ. Kiosk ngừng chấp nhận sau lần đồng bộ kế tiếp. */
    @PostMapping("/{deviceId}/revoke")
    @RequiresPermission(Permission.REVOKE_DEVICE)
    public void revoke(@PathVariable("deviceId") String deviceId,
                       @RequestBody(required = false) RevokeRequest body, HttpServletRequest request) {
        service.revoke(RbacInterceptor.principal(request).subject(), deviceId, body == null ? null : body.reason());
    }
}
