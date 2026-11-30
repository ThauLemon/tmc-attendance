package com.tmc.attendance.audit.rbac;

/** Vai trò theo actor trong đề bài, cộng KIOSK cho lời gọi giữa các service. */
public enum Role {
    EMPLOYEE,
    SUPERVISOR,
    HR,
    SECURITY,
    ADMIN,
    EXECUTIVE,
    /** Tài khoản máy: kiosk dùng để lấy danh sách khóa thiết bị từ identity-service. */
    KIOSK
}
