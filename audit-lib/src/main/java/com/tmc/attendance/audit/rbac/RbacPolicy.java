package com.tmc.attendance.audit.rbac;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Bảng vai trò → quyền, một nơi duy nhất cho cả hệ thống. Thêm vai trò hay quyền mới chỉ sửa bảng này,
 * không sửa controller (OCP).
 */
public final class RbacPolicy {

    private final Map<Role, Set<Permission>> grants;

    public RbacPolicy(Map<Role, Set<Permission>> grants) {
        EnumMap<Role, Set<Permission>> copy = new EnumMap<>(Role.class);
        grants.forEach((role, permissions) -> copy.put(role, Collections.unmodifiableSet(EnumSet.copyOf(permissions))));
        this.grants = Collections.unmodifiableMap(copy);
    }

    /** Chính sách mặc định của TMC. */
    public static RbacPolicy defaultPolicy() {
        Map<Role, Set<Permission>> grants = new EnumMap<>(Role.class);
        grants.put(Role.EMPLOYEE, EnumSet.of(Permission.REGISTER_OWN_DEVICE, Permission.VIEW_OWN_DEVICE));
        grants.put(Role.SUPERVISOR, EnumSet.of(Permission.VIEW_ATTENDANCE));
        grants.put(Role.HR, EnumSet.of(Permission.VIEW_ATTENDANCE, Permission.VIEW_ANOMALIES, Permission.VIEW_DEVICES));
        grants.put(Role.SECURITY, EnumSet.of(Permission.VIEW_ANOMALIES, Permission.REVOKE_DEVICE,
                Permission.RESOLVE_GATE_VERIFICATION, Permission.VIEW_DEVICES));
        grants.put(Role.EXECUTIVE, EnumSet.of(Permission.VIEW_ATTENDANCE, Permission.VIEW_ANOMALIES));
        grants.put(Role.ADMIN, EnumSet.of(Permission.REVOKE_DEVICE, Permission.VIEW_DEVICES,
                Permission.VIEW_ANOMALIES, Permission.VIEW_AUDIT_LOG));
        grants.put(Role.KIOSK, EnumSet.of(Permission.READ_DEVICE_KEYS));
        return new RbacPolicy(grants);
    }

    public boolean isAllowed(Role role, Permission permission) {
        return role != null && grants.getOrDefault(role, Set.of()).contains(permission);
    }

    public Set<Permission> permissionsOf(Role role) {
        return grants.getOrDefault(role, Set.of());
    }
}
