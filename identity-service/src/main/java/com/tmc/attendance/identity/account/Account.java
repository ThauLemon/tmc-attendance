package com.tmc.attendance.identity.account;

import com.tmc.attendance.audit.rbac.Role;

/**
 * Tài khoản đăng nhập.
 *
 * @param username   mã nhân viên (nhân viên) hoặc tên tài khoản (quản trị)
 * @param employeeId mã nhân viên nếu tài khoản thuộc một nhân viên, null với tài khoản máy
 */
public record Account(String username, String passwordHash, Role role, String employeeId, String fullName,
                      boolean active) {
}
