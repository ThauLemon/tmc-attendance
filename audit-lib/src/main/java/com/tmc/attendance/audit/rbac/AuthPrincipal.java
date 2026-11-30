package com.tmc.attendance.audit.rbac;

/**
 * Người (hoặc máy) đang gọi API.
 *
 * @param subject mã đăng nhập: mã nhân viên, tên tài khoản quản trị hoặc mã kiosk. Không chứa ký tự '|'.
 */
public record AuthPrincipal(String subject, Role role) {

    public AuthPrincipal {
        if (subject == null || subject.isBlank() || subject.contains("|")) {
            throw new IllegalArgumentException("subject không hợp lệ");
        }
        if (role == null) {
            throw new IllegalArgumentException("role bắt buộc");
        }
    }
}
