package com.tmc.attendance.audit.rbac;

/**
 * Giao diện kiểm tra phân quyền RBAC (DIP, ISP).
 * Các service chỉ phụ thuộc giao diện này, không gắn cứng vào một cài đặt phân quyền cụ thể.
 */
public interface IRbacAuthorizer {

    boolean isAllowed(Role role, Permission permission);

    /**
     * Kiểm tra quyền; nếu không hợp lệ sẽ ghi audit log ({@code RBAC_DENIED}) và ném {@link RbacAccessDeniedException}.
     */
    void authorize(ActorPrincipal actor, Permission permission, String target);

    /**
     * Kiểm tra quyền và ghi nhận audit log cho thao tác nhạy cảm khi được phép.
     */
    void authorizeAndAudit(ActorPrincipal actor, Permission permission, String action, String target, String detail);
}
