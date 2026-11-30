package com.tmc.attendance.audit.rbac;

/**
 * Danh sách quyền thao tác tối thiểu dùng chung giữa các service trong TMC Attendance.
 */
public enum Permission {
    ATTENDANCE_READ_SELF,
    ATTENDANCE_READ_ALL,
    ATTENDANCE_REVIEW_FLAGGED,
    DEVICE_REGISTER,
    DEVICE_REVOKE,
    KIOSK_SCAN,
    SIMULATOR_CONTROL,
    AUDIT_READ
}
