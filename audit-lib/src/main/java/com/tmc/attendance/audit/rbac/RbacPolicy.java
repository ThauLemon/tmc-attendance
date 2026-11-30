package com.tmc.attendance.audit.rbac;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Ma trận phân quyền Role -> tập Permission bất biến (SRP, OCP).
 *
 * <p>Tách chính sách ra khỏi bộ kiểm tra giúp mở rộng hoặc tùy chỉnh quyền theo môi trường
 * mà không phải sửa mã nguồn {@link DefaultRbacAuthorizer}.
 */
public final class RbacPolicy {

    private final Map<Role, Set<Permission>> grants;

    public RbacPolicy(Map<Role, Set<Permission>> grants) {
        Objects.requireNonNull(grants, "grants không được null");
        Map<Role, Set<Permission>> copy = new EnumMap<>(Role.class);
        for (Map.Entry<Role, Set<Permission>> entry : grants.entrySet()) {
            Role role = Objects.requireNonNull(entry.getKey(), "role không được null");
            Set<Permission> permissions = entry.getValue();
            if (permissions == null || permissions.isEmpty()) {
                copy.put(role, Collections.emptySet());
            } else {
                copy.put(role, Collections.unmodifiableSet(EnumSet.copyOf(permissions)));
            }
        }
        this.grants = Collections.unmodifiableMap(copy);
    }

    /** Ma trận phân quyền mặc định theo nguyên tắc đặc quyền tối thiểu của TMC Attendance. */
    public static RbacPolicy defaultPolicy() {
        Map<Role, Set<Permission>> map = new EnumMap<>(Role.class);
        map.put(Role.EMPLOYEE, EnumSet.of(
                Permission.ATTENDANCE_READ_SELF,
                Permission.DEVICE_REGISTER));
        map.put(Role.GUARD, EnumSet.of(
                Permission.ATTENDANCE_READ_SELF,
                Permission.ATTENDANCE_READ_ALL,
                Permission.ATTENDANCE_REVIEW_FLAGGED,
                Permission.KIOSK_SCAN));
        map.put(Role.HR, EnumSet.of(
                Permission.ATTENDANCE_READ_SELF,
                Permission.ATTENDANCE_READ_ALL,
                Permission.ATTENDANCE_REVIEW_FLAGGED,
                Permission.DEVICE_REGISTER,
                Permission.DEVICE_REVOKE,
                Permission.AUDIT_READ));
        map.put(Role.ADMIN, EnumSet.allOf(Permission.class));
        map.put(Role.KIOSK_AGENT, EnumSet.of(Permission.KIOSK_SCAN));
        return new RbacPolicy(map);
    }

    public boolean allows(Role role, Permission permission) {
        if (role == null || permission == null) {
            return false;
        }
        return grants.getOrDefault(role, Collections.emptySet()).contains(permission);
    }

    public Set<Permission> permissionsOf(Role role) {
        if (role == null) {
            return Collections.emptySet();
        }
        return grants.getOrDefault(role, Collections.emptySet());
    }
}
