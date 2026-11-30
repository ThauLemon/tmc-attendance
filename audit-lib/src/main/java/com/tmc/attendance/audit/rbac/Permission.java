package com.tmc.attendance.audit.rbac;

/** Quyền thao tác. Controller khai báo quyền cần có bằng {@link RequiresPermission}, không khai báo vai trò. */
public enum Permission {
    /** Nhân viên đăng ký điện thoại của chính mình (ADR-08). */
    REGISTER_OWN_DEVICE,
    /** Xem thiết bị của chính mình. */
    VIEW_OWN_DEVICE,
    /** Thu hồi thiết bị bị mất hoặc nghi lộ khóa. */
    REVOKE_DEVICE,
    /** Xem danh sách thiết bị của nhân viên bất kỳ. */
    VIEW_DEVICES,
    /** Kiosk tải danh sách khóa công khai của thiết bị. */
    READ_DEVICE_KEYS,
    /** Xem lịch sử chấm công của nhân viên (dữ liệu cá nhân). */
    VIEW_ATTENDANCE,
    /** Xem bản ghi bất thường: QR dùng lặp, chờ xác minh turnstile. */
    VIEW_ANOMALIES,
    /** Bảo vệ kết luận giao dịch PENDING_VERIFICATION tại kiosk (ADR-10). */
    RESOLVE_GATE_VERIFICATION,
    /** Đọc nhật ký kiểm toán. */
    VIEW_AUDIT_LOG
}
