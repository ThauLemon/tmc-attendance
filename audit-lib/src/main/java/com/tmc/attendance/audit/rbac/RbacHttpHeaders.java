package com.tmc.attendance.audit.rbac;

/**
 * Tên HTTP header và request attribute dùng cho cơ chế RBAC tối thiểu giữa các service.
 */
public final class RbacHttpHeaders {

    public static final String ACTOR_ID = "X-Actor-Id";
    public static final String ACTOR_ROLE = "X-Actor-Role";
    public static final String ACTOR_ATTR = "tmc.rbac.actor";

    private RbacHttpHeaders() {
    }
}
