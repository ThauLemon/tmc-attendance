package com.tmc.attendance.audit.rbac;

import java.util.Locale;

/**
 * Các vai trò tối thiểu trong hệ thống TMC Attendance (nguyên tắc đặc quyền tối thiểu).
 */
public enum Role {
    /** Nhân viên: xem lịch sử chấm công cá nhân và đăng ký thiết bị của chính mình. */
    EMPLOYEE,
    /** Bảo vệ cổng: tra cứu chấm công, đối soát giao dịch PENDING_VERIFICATION / bị gắn cờ, vận hành kiosk. */
    GUARD,
    /** Nhân sự (HR): tra cứu toàn bộ chấm công, hậu kiểm bất thường, thu hồi thiết bị, đọc audit_log. */
    HR,
    /** Quản trị hệ thống: toàn quyền cấu hình, điều khiển simulator, đọc audit_log. */
    ADMIN,
    /** Tài khoản máy của kiosk-agent: chỉ được thực hiện tác vụ quét cổng. */
    KIOSK_AGENT;

    public static Role parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Vai trò (role) không được rỗng");
        }
        try {
            return Role.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Vai trò không hợp lệ: " + raw, e);
        }
    }
}
