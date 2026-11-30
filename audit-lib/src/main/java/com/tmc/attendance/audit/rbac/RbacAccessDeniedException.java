package com.tmc.attendance.audit.rbac;

/**
 * Ngoại lệ khi chủ thể không có đủ quyền thực hiện thao tác yêu cầu.
 */
public class RbacAccessDeniedException extends RuntimeException {

    private final String actorId;
    private final Role role;
    private final Permission requiredPermission;
    private final String target;

    public RbacAccessDeniedException(String actorId, Role role, Permission requiredPermission, String target) {
        super("Từ chối truy cập: actor=" + actorId + " (role=" + role + ") không có quyền "
                + requiredPermission + " trên " + target);
        this.actorId = actorId;
        this.role = role;
        this.requiredPermission = requiredPermission;
        this.target = target;
    }

    public String getActorId() {
        return actorId;
    }

    public Role getRole() {
        return role;
    }

    public Permission getRequiredPermission() {
        return requiredPermission;
    }

    public String getTarget() {
        return target;
    }
}
